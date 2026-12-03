-- Next: one row of synced data per account (saved lists, the current list, settings).
-- Row level security: a signed-in user can only see and change their own row.

create table if not exists public.next_user_data (
  user_id uuid primary key default auth.uid() references auth.users(id) on delete cascade,
  data jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now(),
  constraint next_user_data_size check (pg_column_size(data) < 512000)
);

alter table public.next_user_data enable row level security;

create policy "read own data" on public.next_user_data
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "add own data" on public.next_user_data
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "change own data" on public.next_user_data
  for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "delete own data" on public.next_user_data
  for delete to authenticated using ((select auth.uid()) = user_id);

grant select, insert, update, delete on public.next_user_data to authenticated;
revoke all on public.next_user_data from anon;
