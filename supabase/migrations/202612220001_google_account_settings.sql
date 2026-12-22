-- Private Google-account settings sync for R.MusEnce.
-- Only portable user preferences belong here. Device grants and app allowlists
-- remain local and must be filtered by the Android/Desktop settings adapters.
create table if not exists public.rmusence_user_settings (
    user_id uuid primary key references auth.users(id) on delete cascade,
    settings jsonb not null default '{}'::jsonb,
    updated_at timestamptz not null default now(),
    constraint rmusence_user_settings_object check (jsonb_typeof(settings) = 'object'),
    constraint rmusence_user_settings_size check (octet_length(settings::text) <= 262144)
);

alter table public.rmusence_user_settings enable row level security;
revoke all on public.rmusence_user_settings from anon;
revoke all on public.rmusence_user_settings from authenticated;

create policy "Users can read their own application settings"
    on public.rmusence_user_settings for select
    to authenticated using (auth.uid() = user_id);
create policy "Users can create their own application settings"
    on public.rmusence_user_settings for insert
    to authenticated with check (auth.uid() = user_id);
create policy "Users can update their own application settings"
    on public.rmusence_user_settings for update
    to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

grant select, insert, update on public.rmusence_user_settings to authenticated;

-- Atomic compare-and-set prevents an older device snapshot from replacing a newer one.
create or replace function public.rmusence_compare_and_set_user_settings(
    p_settings jsonb,
    p_expected_updated_at timestamptz
)
returns table(settings jsonb, updated_at timestamptz)
language plpgsql
security invoker
set search_path = pg_catalog, public
as $fn$
declare
    v_user_id uuid := auth.uid();
    v_row public.rmusence_user_settings%rowtype;
begin
    if v_user_id is null then
        raise exception 'authentication_required' using errcode = '28000';
    end if;
    if p_settings is null or jsonb_typeof(p_settings) <> 'object' then
        raise exception 'settings_must_be_json_object' using errcode = '22023';
    end if;

    if p_expected_updated_at is null then
        insert into public.rmusence_user_settings (user_id, settings)
        values (v_user_id, p_settings)
        on conflict (user_id) do nothing
        returning * into v_row;
    else
        update public.rmusence_user_settings as target
           set settings = p_settings
         where target.user_id = v_user_id
           and target.updated_at = p_expected_updated_at
        returning target.* into v_row;
    end if;

    if not found then
        return;
    end if;

    return query select v_row.settings, v_row.updated_at;
end;
$fn$;

revoke all on function public.rmusence_compare_and_set_user_settings(jsonb, timestamptz) from public, anon;
grant execute on function public.rmusence_compare_and_set_user_settings(jsonb, timestamptz) to authenticated;

-- Keep the timestamp authoritative for cross-device conflict resolution.
create or replace function public.rmusence_touch_user_settings_updated_at()
returns trigger
language plpgsql
set search_path = pg_catalog, public
as $$
begin
    new.updated_at := now();
    return new;
end;
$$;

drop trigger if exists rmusence_user_settings_touch_updated_at
    on public.rmusence_user_settings;
create trigger rmusence_user_settings_touch_updated_at
    before update on public.rmusence_user_settings
    for each row execute function public.rmusence_touch_user_settings_updated_at();

-- Account data deletion must include the newly added settings row as well.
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
    delete from public.rmusence_user_settings where user_id = v_user_id;
    delete from public.rmusence_user_listening_stats where user_id = v_user_id;
    delete from public.rmusence_global_users where user_id = v_user_id;
    return jsonb_build_object('deleted', true);
end;
$$;

revoke all on function public.rmusence_delete_my_cloud_data() from public, anon;
grant execute on function public.rmusence_delete_my_cloud_data() to authenticated;
