-- Google-account based private listening-history sync and fresh global user metrics.
-- This migration intentionally starts the global user counter at zero.
create table if not exists public.rmusence_user_listening_stats (
    user_id uuid primary key references auth.users(id) on delete cascade,
    history jsonb not null default '{}'::jsonb,
    updated_at timestamptz not null default now(),
    constraint rmusence_stats_history_object check (jsonb_typeof(history) = 'object'),
    constraint rmusence_stats_history_size check (octet_length(history::text) <= 1048576)
);

alter table public.rmusence_user_listening_stats enable row level security;
revoke all on public.rmusence_user_listening_stats from anon;
revoke all on public.rmusence_user_listening_stats from authenticated;
create policy "Users can read their own listening history"
    on public.rmusence_user_listening_stats for select
    to authenticated using (auth.uid() = user_id);
create policy "Users can create their own listening history"
    on public.rmusence_user_listening_stats for insert
    to authenticated with check (auth.uid() = user_id);
create policy "Users can update their own listening history"
    on public.rmusence_user_listening_stats for update
    to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);
grant select, insert, update, delete on public.rmusence_user_listening_stats to authenticated;

-- One row per Supabase Auth user (Google identity maps to one stable auth UID).
-- No old device/install records are imported, so this global counter begins at zero.
create table if not exists public.rmusence_global_users (
    user_id uuid primary key references auth.users(id) on delete cascade,
    first_seen_at timestamptz not null default now()
);
alter table public.rmusence_global_users enable row level security;
revoke all on public.rmusence_global_users from anon, authenticated;

create or replace function public.rmusence_register_global_user()
returns bigint
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
    v_user_id uuid := auth.uid();
    v_count bigint;
begin
    if v_user_id is null then
        raise exception 'authentication_required' using errcode = '28000';
    end if;
    insert into public.rmusence_global_users(user_id)
    values (v_user_id)
    on conflict (user_id) do nothing;
    select count(*) into v_count from public.rmusence_global_users;
    return v_count;
end;
$$;

create or replace function public.rmusence_global_user_count()
returns bigint
language sql
security definer
set search_path = pg_catalog, public
as $$
    select count(*) from public.rmusence_global_users;
$$;

create or replace function public.rmusence_delete_my_cloud_data()
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
    v_user_id uuid := auth.uid();
begin
    if v_user_id is null then
        raise exception 'authentication_required' using errcode = '28000';
    end if;
    delete from public.rmusence_user_listening_stats where user_id = v_user_id;
    delete from public.rmusence_global_users where user_id = v_user_id;
    return jsonb_build_object('deleted', true);
end;
$$;

revoke all on function public.rmusence_register_global_user() from public, anon;
revoke all on function public.rmusence_global_user_count() from public;
revoke all on function public.rmusence_delete_my_cloud_data() from public, anon;
grant execute on function public.rmusence_register_global_user() to authenticated;
grant execute on function public.rmusence_global_user_count() to anon, authenticated;
grant execute on function public.rmusence_delete_my_cloud_data() to authenticated;
