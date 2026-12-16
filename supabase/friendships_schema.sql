-- Two-way Friendship system & user search RPCs for Expense Tracker (Phase 6.3).
-- Prerequisite: supabase/leaderboard_schema.sql & supabase/username_login.sql
-- Run once in Supabase Dashboard -> SQL Editor. Safe to re-run.

create table if not exists public.friendships (
  id uuid primary key default gen_random_uuid(),
  requester_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  addressee_id uuid not null references auth.users (id) on delete cascade,
  status text not null default 'PENDING' check (status in ('PENDING', 'ACCEPTED')),
  created_at timestamptz not null default clock_timestamp(),
  updated_at timestamptz not null default clock_timestamp(),
  constraint friendships_no_self check (requester_id <> addressee_id)
);

-- Prevent duplicate friendship pairs regardless of request direction (A->B vs B->A).
create unique index if not exists friendships_pair_unique_idx
  on public.friendships (least(requester_id, addressee_id), greatest(requester_id, addressee_id));

create index if not exists friendships_requester_idx
  on public.friendships (requester_id, status);

create index if not exists friendships_addressee_idx
  on public.friendships (addressee_id, status);

create or replace function public.friendships_touch_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at := clock_timestamp();
  return new;
end;
$$;

drop trigger if exists friendships_touch_updated_at_trg on public.friendships;
create trigger friendships_touch_updated_at_trg
  before update on public.friendships
  for each row execute function public.friendships_touch_updated_at();

alter table public.friendships enable row level security;
revoke all on public.friendships from anon;

drop policy if exists "friendships: select own" on public.friendships;
drop policy if exists "friendships: insert pending" on public.friendships;
drop policy if exists "friendships: addressee accept" on public.friendships;
drop policy if exists "friendships: delete own" on public.friendships;

create policy "friendships: select own" on public.friendships
  for select to authenticated
  using (requester_id = auth.uid() or addressee_id = auth.uid());

create policy "friendships: insert pending" on public.friendships
  for insert to authenticated
  with check (requester_id = auth.uid() and addressee_id <> auth.uid() and status = 'PENDING');

create policy "friendships: addressee accept" on public.friendships
  for update to authenticated
  using (addressee_id = auth.uid() and status = 'PENDING')
  with check (addressee_id = auth.uid() and status = 'ACCEPTED');

create policy "friendships: delete own" on public.friendships
  for delete to authenticated
  using (requester_id = auth.uid() or addressee_id = auth.uid());

-- Lookup a user by exact @username across leaderboard_profiles and profiles (never exposes email).
create or replace function public.search_user_by_username(p_username text)
returns table (
  user_id uuid,
  display_name text,
  username text,
  streak_days integer,
  total_safe_days integer,
  stage text
)
language sql
stable
security definer
set search_path = ''
as $$
  with clean as (
    select lower(ltrim(trim(coalesce(p_username, '')), '@')) as handle
  ),
  matched as (
    select
      lp.user_id,
      coalesce(nullif(trim(lp.display_name), ''), '@' || c.handle) as display_name,
      '@' || lower(ltrim(lp.username, '@')) as username,
      lp.streak_days,
      lp.total_safe_days,
      lp.stage,
      1 as priority
    from public.leaderboard_profiles lp
    cross join clean c
    where auth.uid() is not null
      and c.handle <> ''
      and lower(ltrim(lp.username, '@')) = c.handle

    union all

    select
      p.id as user_id,
      coalesce(
        nullif(trim(lp.display_name), ''),
        nullif(trim(u.raw_user_meta_data ->> 'display_name'), ''),
        p.username
      ) as display_name,
      '@' || lower(p.username) as username,
      coalesce(lp.streak_days, 0) as streak_days,
      coalesce(lp.total_safe_days, 0) as total_safe_days,
      coalesce(lp.stage, 'BABY') as stage,
      2 as priority
    from public.profiles p
    join auth.users u on u.id = p.id
    left join public.leaderboard_profiles lp on lp.user_id = p.id
    cross join clean c
    where auth.uid() is not null
      and c.handle <> ''
      and lower(p.username) = c.handle
  )
  select
    m.user_id,
    m.display_name,
    m.username,
    m.streak_days,
    m.total_safe_days,
    m.stage
  from matched m
  order by m.priority asc
  limit 1;
$$;

revoke all on function public.search_user_by_username(text) from public, anon;
grant execute on function public.search_user_by_username(text) to authenticated;

-- Fetch all friendships of the current user together with the counterparty profile in 1 round-trip.
create or replace function public.get_my_friendships_with_profiles()
returns table (
  id uuid,
  requester_id uuid,
  addressee_id uuid,
  status text,
  created_at timestamptz,
  other_user_id uuid,
  display_name text,
  username text,
  streak_days integer,
  total_safe_days integer,
  stage text
)
language sql
stable
security definer
set search_path = ''
as $$
  select
    f.id,
    f.requester_id,
    f.addressee_id,
    f.status,
    f.created_at,
    case when f.requester_id = auth.uid() then f.addressee_id else f.requester_id end as other_user_id,
    coalesce(
      nullif(trim(lp.display_name), ''),
      nullif(trim(u.raw_user_meta_data ->> 'display_name'), ''),
      nullif(trim(p.username), ''),
      'user'
    ) as display_name,
    coalesce(
      case
        when nullif(trim(lp.username), '') is not null
          then '@' || lower(ltrim(trim(lp.username), '@'))
        when nullif(trim(p.username), '') is not null
          then '@' || lower(trim(p.username))
        else '@user'
      end,
      '@user'
    ) as username,
    coalesce(lp.streak_days, 0) as streak_days,
    coalesce(lp.total_safe_days, 0) as total_safe_days,
    coalesce(lp.stage, 'BABY') as stage
  from public.friendships f
  left join public.leaderboard_profiles lp
    on lp.user_id = (case when f.requester_id = auth.uid() then f.addressee_id else f.requester_id end)
  left join public.profiles p
    on p.id = (case when f.requester_id = auth.uid() then f.addressee_id else f.requester_id end)
  left join auth.users u
    on u.id = (case when f.requester_id = auth.uid() then f.addressee_id else f.requester_id end)
  where auth.uid() is not null
    and (f.requester_id = auth.uid() or f.addressee_id = auth.uid())
  order by f.created_at desc;
$$;

revoke all on function public.get_my_friendships_with_profiles() from public, anon;
grant execute on function public.get_my_friendships_with_profiles() to authenticated;
