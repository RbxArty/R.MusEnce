create table if not exists public.rmusence_user_wrapped (
    user_id uuid not null references auth.users(id) on delete cascade,
    year integer not null check (year between 2000 and 9999),
    snapshot jsonb not null check (jsonb_typeof(snapshot) = 'object' and octet_length(snapshot::text) <= 262144),
    created_at timestamptz not null default now(),
    primary key (user_id, year)
);
alter table public.rmusence_user_wrapped enable row level security;
revoke all on public.rmusence_user_wrapped from public, anon, authenticated;
grant select, insert, delete on public.rmusence_user_wrapped to authenticated;
create policy wrapped_select_own on public.rmusence_user_wrapped for select to authenticated using (auth.uid() = user_id);
create policy wrapped_insert_own on public.rmusence_user_wrapped for insert to authenticated with check (auth.uid() = user_id);
create policy wrapped_delete_own on public.rmusence_user_wrapped for delete to authenticated using (auth.uid() = user_id);
