-- Store listening history as one compact JSON document per calendar day.
-- This removes the single-row 1 MiB ceiling and avoids downloading unchanged history.
create table if not exists public.rmusence_user_listening_history_days (
    user_id uuid not null references auth.users(id) on delete cascade,
    day date not null,
    history_day jsonb not null,
    updated_at timestamptz not null default now(),
    primary key (user_id, day),
    constraint rmusence_history_day_object check (jsonb_typeof(history_day) = 'object')
);

create index if not exists rmusence_history_days_user_updated_idx
    on public.rmusence_user_listening_history_days (user_id, updated_at);

alter table public.rmusence_user_listening_history_days enable row level security;
revoke all on public.rmusence_user_listening_history_days from anon;
revoke all on public.rmusence_user_listening_history_days from authenticated;

create policy "Users can read their own listening history days"
    on public.rmusence_user_listening_history_days for select
    to authenticated using (auth.uid() = user_id);
create policy "Users can create their own listening history days"
    on public.rmusence_user_listening_history_days for insert
    to authenticated with check (auth.uid() = user_id);
create policy "Users can update their own listening history days"
    on public.rmusence_user_listening_history_days for update
    to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);
create policy "Users can delete their own listening history days"
    on public.rmusence_user_listening_history_days for delete
    to authenticated using (auth.uid() = user_id);

grant select, insert, update, delete on public.rmusence_user_listening_history_days to authenticated;

-- Keep account-wide deletion complete after introducing the day-partitioned table.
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
    delete from public.rmusence_user_listening_history_days where user_id = v_user_id;
    delete from public.rmusence_user_listening_stats where user_id = v_user_id;
    delete from public.rmusence_global_users where user_id = v_user_id;
    return jsonb_build_object('deleted', true);
end;
$$;

revoke all on function public.rmusence_delete_my_cloud_data() from public, anon;
grant execute on function public.rmusence_delete_my_cloud_data() to authenticated;
