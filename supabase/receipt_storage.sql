-- Receipt photo backup for Expense Tracker.
-- Run once in Supabase Dashboard -> SQL Editor, after sync_schema.sql. Safe to re-run.
--
-- Photos live in the private bucket "receipts" at <user_id>/<transaction uuid>/<file name>.
-- transactions.image_path points at the photo; null = no photo on the server.

alter table public.transactions add column if not exists image_path text;

insert into storage.buckets (id, name, public)
values ('receipts', 'receipts', false)
on conflict (id) do nothing;

-- Each user reads and writes only the folder named after their own id.
drop policy if exists "receipts: select own" on storage.objects;
drop policy if exists "receipts: insert own" on storage.objects;
drop policy if exists "receipts: update own" on storage.objects;
drop policy if exists "receipts: delete own" on storage.objects;

create policy "receipts: select own" on storage.objects for select to authenticated
  using (bucket_id = 'receipts' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "receipts: insert own" on storage.objects for insert to authenticated
  with check (bucket_id = 'receipts' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "receipts: update own" on storage.objects for update to authenticated
  using (bucket_id = 'receipts' and (storage.foldername(name))[1] = auth.uid()::text)
  with check (bucket_id = 'receipts' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "receipts: delete own" on storage.objects for delete to authenticated
  using (bucket_id = 'receipts' and (storage.foldername(name))[1] = auth.uid()::text);
