-- Device-code pairing and private cloud sync for R.MusEnce.
-- No Discord account identifiers, OAuth tokens, or Discord credentials are stored.
create extension if not exists pgcrypto with schema extensions;

create table if not exists public.ym_sync_devices (
    id uuid primary key default gen_random_uuid(),
    sync_group_id uuid not null,
    token_hash bytea not null unique,
    platform text not null default 'unknown' check (platform in ('android', 'windows', 'linux', 'unknown')),
    created_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now(),
    revoked_at timestamptz
);
create index if not exists ym_sync_devices_group_idx on public.ym_sync_devices(sync_group_id);

create table if not exists public.ym_sync_pair_codes (
    id uuid primary key default gen_random_uuid(),
    owner_device_id uuid not null references public.ym_sync_devices(id) on delete cascade,
    code_hash bytea not null unique,
    expires_at timestamptz not null,
    consumed_at timestamptz,
    created_at timestamptz not null default now()
);
create index if not exists ym_sync_pair_codes_expiry_idx on public.ym_sync_pair_codes(expires_at);

create table if not exists public.ym_sync_documents (
    sync_group_id uuid primary key,
    revision bigint not null default 0,
    payload jsonb not null default '{"profiles":[],"settings":{}}'::jsonb,
    updated_at timestamptz not null default now(),
    updated_by_device_id uuid references public.ym_sync_devices(id)
);

alter table public.ym_sync_devices enable row level security;
alter table public.ym_sync_pair_codes enable row level security;
alter table public.ym_sync_documents enable row level security;
revoke all on public.ym_sync_devices from anon, authenticated;
revoke all on public.ym_sync_pair_codes from anon, authenticated;
revoke all on public.ym_sync_documents from anon, authenticated;

create or replace function public.ym_sync_register_device(
    p_device_token text,
    p_platform text default 'unknown'
) returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, extensions
as $
declare v_group_id uuid; v_device_id uuid;
begin
    if p_device_token is null or p_device_token !~ '^[A-Fa-f0-9]{64}(p_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_code text;
begin
    if p_device_token is null or p_device_token !~ '^[A-Fa-f0-9]{64} then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(lower(p_device_token), 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_code := upper(encode(extensions.gen_random_bytes(6), 'hex'));
    delete from public.ym_sync_pair_codes
    where owner_device_id = v_device.id and (consumed_at is not null or expires_at <= now());
    insert into public.ym_sync_pair_codes(owner_device_id, code_hash, expires_at)
    values (v_device.id, extensions.digest(convert_to(v_code, 'UTF8'), 'sha256'), now() + interval '5 minutes');
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('code', v_code, 'expires_in_seconds', 300);
end;
$$;

create or replace function public.ym_sync_redeem_pair_code(p_code text, p_new_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_pair public.ym_sync_pair_codes%rowtype; v_owner public.ym_sync_devices%rowtype;
        v_new_device_id uuid; v_payload jsonb; v_revision bigint;
begin
    if p_code is null or p_code !~ '^[A-Fa-f0-9]{12}$'
       or p_new_device_token is null or p_new_device_token !~ '^[A-Fa-f0-9]{64} then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(lower(p_new_device_token), 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('device_id', v_device.id, 'sync_group_id', v_device.sync_group_id, 'revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'device_id', v_device.id, 'sync_group_id', v_device.sync_group_id, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'device_id', v_device.id, 'sync_group_id', v_device.sync_group_id,
                              'revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return jsonb_build_object('revoked', found);
end;
$;

revoke all on function public.ym_sync_register_device(text, text) from public;
revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_register_device(text, text) to anon, authenticated;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_group_id := gen_random_uuid();
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_group_id, extensions.digest(convert_to(lower(p_device_token), 'UTF8'), 'sha256'), p_platform)
    returning id into v_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_group_id);
    return jsonb_build_object('device_id', v_device_id, 'sync_group_id', v_group_id,
                              'revision', 0, 'payload', '{"profiles":[],"settings":{}}'::jsonb);
end;
$;

create or replace function public.ym_sync_create_pair_code(p_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_code text;
begin
    if p_device_token is null or length(p_device_token) < 40 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_code := upper(encode(extensions.gen_random_bytes(6), 'hex'));
    delete from public.ym_sync_pair_codes
    where owner_device_id = v_device.id and (consumed_at is not null or expires_at <= now());
    insert into public.ym_sync_pair_codes(owner_device_id, code_hash, expires_at)
    values (v_device.id, extensions.digest(convert_to(v_code, 'UTF8'), 'sha256'), now() + interval '5 minutes');
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('code', v_code, 'expires_in_seconds', 300);
end;
$$;

create or replace function public.ym_sync_redeem_pair_code(p_code text, p_new_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_pair public.ym_sync_pair_codes%rowtype; v_owner public.ym_sync_devices%rowtype;
        v_new_device_id uuid; v_payload jsonb; v_revision bigint;
begin
    if p_code is null or p_code !~ '^[A-Fa-f0-9]{12}$'
       or p_new_device_token is null or length(p_new_device_token) < 40 then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(p_new_device_token, 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'revision', v_doc.revision,
                              'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns boolean language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_code := upper(encode(extensions.gen_random_bytes(6), 'hex'));
    delete from public.ym_sync_pair_codes
    where owner_device_id = v_device.id and (consumed_at is not null or expires_at <= now());
    insert into public.ym_sync_pair_codes(owner_device_id, code_hash, expires_at)
    values (v_device.id, extensions.digest(convert_to(v_code, 'UTF8'), 'sha256'), now() + interval '5 minutes');
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('code', v_code, 'expires_in_seconds', 300);
end;
$$;

create or replace function public.ym_sync_redeem_pair_code(p_code text, p_new_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_pair public.ym_sync_pair_codes%rowtype; v_owner public.ym_sync_devices%rowtype;
        v_new_device_id uuid; v_payload jsonb; v_revision bigint;
begin
    if p_code is null or p_code !~ '^[A-Fa-f0-9]{12}$'
       or p_new_device_token is null or length(p_new_device_token) < 40 then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(p_new_device_token, 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'revision', v_doc.revision,
                              'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns boolean language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_group_id := gen_random_uuid();
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_group_id, extensions.digest(convert_to(lower(p_device_token), 'UTF8'), 'sha256'), p_platform)
    returning id into v_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_group_id);
    return jsonb_build_object('device_id', v_device_id, 'sync_group_id', v_group_id,
                              'revision', 0, 'payload', '{"profiles":[],"settings":{}}'::jsonb);
end;
$;

create or replace function public.ym_sync_create_pair_code(p_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_code text;
begin
    if p_device_token is null or length(p_device_token) < 40 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_code := upper(encode(extensions.gen_random_bytes(6), 'hex'));
    delete from public.ym_sync_pair_codes
    where owner_device_id = v_device.id and (consumed_at is not null or expires_at <= now());
    insert into public.ym_sync_pair_codes(owner_device_id, code_hash, expires_at)
    values (v_device.id, extensions.digest(convert_to(v_code, 'UTF8'), 'sha256'), now() + interval '5 minutes');
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('code', v_code, 'expires_in_seconds', 300);
end;
$$;

create or replace function public.ym_sync_redeem_pair_code(p_code text, p_new_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_pair public.ym_sync_pair_codes%rowtype; v_owner public.ym_sync_devices%rowtype;
        v_new_device_id uuid; v_payload jsonb; v_revision bigint;
begin
    if p_code is null or p_code !~ '^[A-Fa-f0-9]{12}$'
       or p_new_device_token is null or length(p_new_device_token) < 40 then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(p_new_device_token, 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'revision', v_doc.revision,
                              'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns boolean language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
 then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(p_new_device_token, 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'revision', v_doc.revision,
                              'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns boolean language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_group_id := gen_random_uuid();
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_group_id, extensions.digest(convert_to(lower(p_device_token), 'UTF8'), 'sha256'), p_platform)
    returning id into v_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_group_id);
    return jsonb_build_object('device_id', v_device_id, 'sync_group_id', v_group_id,
                              'revision', 0, 'payload', '{"profiles":[],"settings":{}}'::jsonb);
end;
$;

create or replace function public.ym_sync_create_pair_code(p_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_code text;
begin
    if p_device_token is null or length(p_device_token) < 40 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_code := upper(encode(extensions.gen_random_bytes(6), 'hex'));
    delete from public.ym_sync_pair_codes
    where owner_device_id = v_device.id and (consumed_at is not null or expires_at <= now());
    insert into public.ym_sync_pair_codes(owner_device_id, code_hash, expires_at)
    values (v_device.id, extensions.digest(convert_to(v_code, 'UTF8'), 'sha256'), now() + interval '5 minutes');
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('code', v_code, 'expires_in_seconds', 300);
end;
$$;

create or replace function public.ym_sync_redeem_pair_code(p_code text, p_new_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_pair public.ym_sync_pair_codes%rowtype; v_owner public.ym_sync_devices%rowtype;
        v_new_device_id uuid; v_payload jsonb; v_revision bigint;
begin
    if p_code is null or p_code !~ '^[A-Fa-f0-9]{12}$'
       or p_new_device_token is null or length(p_new_device_token) < 40 then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(p_new_device_token, 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'revision', v_doc.revision,
                              'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns boolean language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_code := upper(encode(extensions.gen_random_bytes(6), 'hex'));
    delete from public.ym_sync_pair_codes
    where owner_device_id = v_device.id and (consumed_at is not null or expires_at <= now());
    insert into public.ym_sync_pair_codes(owner_device_id, code_hash, expires_at)
    values (v_device.id, extensions.digest(convert_to(v_code, 'UTF8'), 'sha256'), now() + interval '5 minutes');
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('code', v_code, 'expires_in_seconds', 300);
end;
$$;

create or replace function public.ym_sync_redeem_pair_code(p_code text, p_new_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_pair public.ym_sync_pair_codes%rowtype; v_owner public.ym_sync_devices%rowtype;
        v_new_device_id uuid; v_payload jsonb; v_revision bigint;
begin
    if p_code is null or p_code !~ '^[A-Fa-f0-9]{12}$'
       or p_new_device_token is null or length(p_new_device_token) < 40 then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(p_new_device_token, 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'revision', v_doc.revision,
                              'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns boolean language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_group_id := gen_random_uuid();
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_group_id, extensions.digest(convert_to(lower(p_device_token), 'UTF8'), 'sha256'), p_platform)
    returning id into v_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_group_id);
    return jsonb_build_object('device_id', v_device_id, 'sync_group_id', v_group_id,
                              'revision', 0, 'payload', '{"profiles":[],"settings":{}}'::jsonb);
end;
$;

create or replace function public.ym_sync_create_pair_code(p_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_code text;
begin
    if p_device_token is null or length(p_device_token) < 40 then
        raise exception 'invalid_device_token' using errcode = '22023';
    end if;
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    v_code := upper(encode(extensions.gen_random_bytes(6), 'hex'));
    delete from public.ym_sync_pair_codes
    where owner_device_id = v_device.id and (consumed_at is not null or expires_at <= now());
    insert into public.ym_sync_pair_codes(owner_device_id, code_hash, expires_at)
    values (v_device.id, extensions.digest(convert_to(v_code, 'UTF8'), 'sha256'), now() + interval '5 minutes');
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('code', v_code, 'expires_in_seconds', 300);
end;
$$;

create or replace function public.ym_sync_redeem_pair_code(p_code text, p_new_device_token text, p_platform text default 'unknown')
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_pair public.ym_sync_pair_codes%rowtype; v_owner public.ym_sync_devices%rowtype;
        v_new_device_id uuid; v_payload jsonb; v_revision bigint;
begin
    if p_code is null or p_code !~ '^[A-Fa-f0-9]{12}$'
       or p_new_device_token is null or length(p_new_device_token) < 40 then
        raise exception 'invalid_pairing_input' using errcode = '22023';
    end if;
    update public.ym_sync_pair_codes set consumed_at = now()
    where code_hash = extensions.digest(convert_to(upper(p_code), 'UTF8'), 'sha256')
      and consumed_at is null and expires_at > now()
    returning * into v_pair;
    if not found then raise exception 'pair_code_invalid_or_expired' using errcode = '22023'; end if;
    select * into v_owner from public.ym_sync_devices
    where id = v_pair.owner_device_id and revoked_at is null;
    if not found then raise exception 'source_device_revoked' using errcode = '28000'; end if;
    if p_platform not in ('android', 'windows', 'linux', 'unknown') then
        raise exception 'invalid_platform' using errcode = '22023';
    end if;
    insert into public.ym_sync_devices(sync_group_id, token_hash, platform)
    values (v_owner.sync_group_id, extensions.digest(convert_to(p_new_device_token, 'UTF8'), 'sha256'), p_platform)
    returning id into v_new_device_id;
    insert into public.ym_sync_documents(sync_group_id) values (v_owner.sync_group_id) on conflict do nothing;
    select revision, payload into v_revision, v_payload from public.ym_sync_documents
    where sync_group_id = v_owner.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_owner.id;
    return jsonb_build_object('device_id', v_new_device_id, 'sync_group_id', v_owner.sync_group_id,
                              'revision', v_revision, 'payload', v_payload);
end;
$$;

create or replace function public.ym_sync_get_state(p_device_token text)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) on conflict do nothing;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('revision', v_doc.revision, 'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_put_state(p_device_token text, p_payload jsonb, p_expected_revision bigint)
returns jsonb language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype; v_doc public.ym_sync_documents%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null
    for update;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    if p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 262144
       or jsonb_typeof(p_payload->'profiles') <> 'array'
       or jsonb_typeof(p_payload->'settings') <> 'object' then
        raise exception 'invalid_sync_payload' using errcode = '22023';
    end if;
    select * into v_doc from public.ym_sync_documents where sync_group_id = v_device.sync_group_id for update;
    if not found then
        insert into public.ym_sync_documents(sync_group_id) values (v_device.sync_group_id) returning * into v_doc;
    end if;
    if v_doc.revision <> p_expected_revision then
        return jsonb_build_object('conflict', true, 'revision', v_doc.revision, 'payload', v_doc.payload);
    end if;
    update public.ym_sync_documents set payload = p_payload, revision = revision + 1,
        updated_at = now(), updated_by_device_id = v_device.id
    where sync_group_id = v_device.sync_group_id returning * into v_doc;
    update public.ym_sync_devices set last_seen_at = now() where id = v_device.id;
    return jsonb_build_object('conflict', false, 'revision', v_doc.revision,
                              'payload', v_doc.payload, 'updated_at', v_doc.updated_at);
end;
$$;

create or replace function public.ym_sync_revoke_device(p_device_token text, p_target_device_id uuid)
returns boolean language plpgsql security definer
set search_path = pg_catalog, public, extensions
as $$
declare v_device public.ym_sync_devices%rowtype;
begin
    select * into v_device from public.ym_sync_devices
    where token_hash = extensions.digest(convert_to(p_device_token, 'UTF8'), 'sha256') and revoked_at is null;
    if not found then raise exception 'device_not_paired' using errcode = '28000'; end if;
    update public.ym_sync_devices set revoked_at = now()
    where id = p_target_device_id and sync_group_id = v_device.sync_group_id
      and id <> v_device.id and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.ym_sync_create_pair_code(text, text) from public;
revoke all on function public.ym_sync_redeem_pair_code(text, text, text) from public;
revoke all on function public.ym_sync_get_state(text) from public;
revoke all on function public.ym_sync_put_state(text, jsonb, bigint) from public;
revoke all on function public.ym_sync_revoke_device(text, uuid) from public;
grant execute on function public.ym_sync_create_pair_code(text, text) to anon, authenticated;
grant execute on function public.ym_sync_redeem_pair_code(text, text, text) to anon, authenticated;
grant execute on function public.ym_sync_get_state(text) to anon, authenticated;
grant execute on function public.ym_sync_put_state(text, jsonb, bigint) to anon, authenticated;
grant execute on function public.ym_sync_revoke_device(text, uuid) to anon, authenticated;
