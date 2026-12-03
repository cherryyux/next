-- Next: cloud sync storage.
-- Each sync code becomes a key (a SHA-256 hash made on the device). The app can only
-- reach the data through the two functions below, and only with the right key, so
-- nobody can list or read other people's data.

create table if not exists public.next_sync (
  key text primary key check (char_length(key) = 64),
  data jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.next_sync enable row level security;
-- No policies on purpose: the table is closed to the public API.

create or replace function public.next_pull(p_key text)
returns jsonb
language sql
stable
security definer
set search_path = public
as $$
  select data from public.next_sync where key = p_key;
$$;

create or replace function public.next_push(p_key text, p_data jsonb)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  if char_length(p_key) <> 64 then
    raise exception 'bad key';
  end if;
  if pg_column_size(p_data) > 512000 then
    raise exception 'too large';
  end if;
  insert into public.next_sync (key, data, updated_at)
  values (p_key, p_data, now())
  on conflict (key) do update set data = excluded.data, updated_at = now();
end;
$$;

revoke all on function public.next_pull(text) from public;
revoke all on function public.next_push(text, jsonb) from public;
grant execute on function public.next_pull(text) to anon, authenticated;
grant execute on function public.next_push(text, jsonb) to anon, authenticated;
