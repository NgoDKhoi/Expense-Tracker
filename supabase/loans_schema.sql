-- Two-way sync table for personal lend / borrow records (Phase 6.2 — Hệ thống Ký gửi).
-- Requires supabase/sync_schema.sql to have been run first (depends on public.wallets and public.sync_before_write()).
-- Run once in Supabase Dashboard -> SQL Editor. Safe to re-run.

create table if not exists public.loans (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id uuid not null,
  wallet_id uuid not null,
  type text not null check (type in ('LEND', 'BORROW')),
  counterparty_name text not null,
  amount double precision not null,
  paid_amount double precision not null default 0,
  status text not null check (status in ('OPEN', 'SETTLED')),
  due_date_millis bigint not null default 0,
  created_at_millis bigint not null default 0,
  settled_at_millis bigint not null default 0,
  note text,
  reminder_count integer not null default 0,
  last_reminded_at_millis bigint not null default 0,
  updated_at bigint not null,
  deleted boolean not null default false,
  synced_at timestamptz not null default clock_timestamp(),
  primary key (user_id, id),
  foreign key (user_id, wallet_id) references public.wallets (user_id, id) on delete cascade
);

create index if not exists loans_user_synced on public.loans (user_id, synced_at);

drop trigger if exists loans_sync_before_write on public.loans;
create trigger loans_sync_before_write
  before insert or update on public.loans
  for each row execute function public.sync_before_write();

alter table public.loans enable row level security;

drop policy if exists "own rows: select" on public.loans;
drop policy if exists "own rows: insert" on public.loans;
drop policy if exists "own rows: update" on public.loans;
create policy "own rows: select" on public.loans for select to authenticated using (user_id = auth.uid());
create policy "own rows: insert" on public.loans for insert to authenticated with check (user_id = auth.uid());
create policy "own rows: update" on public.loans for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

revoke all on public.loans from anon;
