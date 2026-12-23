-- R.MusEnce: idempotent cloud ledger for locally collected listening events.
-- The Android app must keep its own durable local outbox. This table is the
-- authenticated cloud destination; local playback never depends on this schema.
--
-- Apply after the existing Google-account statistics/settings migrations.

create table if not exists public.rmusence_listening_events (
    user_id uuid not null references auth.users(id) on delete cascade,
    event_id uuid not null,
    track_title text not null check (length(track_title) between 1 and 240),
    artist_name text not null default '' check (length(artist_name) <= 240),
    album_name text check (album_name is null or length(album_name) <= 240),
    source_app text not null default '' check (length(source_app) <= 160),
    started_at timestamptz not null,
    duration_ms bigint not null default 0 check (duration_ms between 0 and 86400000),
    recorded_at timestamptz not null default now(),
    primary key (user_id, event_id)
);

create index if not exists rmusence_listening_events_user_started
    on public.rmusence_listening_events(user_id, started_at desc);

alter table public.rmusence_listening_events enable row level security;
revoke all on public.rmusence_listening_events from anon, authenticated;

create policy "Users can read their own listening events"
    on public.rmusence_listening_events
    for select to authenticated
    using (auth.uid() = user_id);

create policy "Users can insert their own listening events"
    on public.rmusence_listening_events
    for insert to authenticated
    with check (auth.uid() = user_id);

grant select, insert on public.rmusence_listening_events to authenticated;

-- Accept a batch from the app's durable outbox. event_id is generated locally
-- once and reused on every retry, so network retries cannot inflate statistics.
create or replace function public.rmusence_sync_listening_events(p_events jsonb)
returns integer
language plpgsql
security invoker
set search_path = pg_catalog, public
as $fn$
declare
    v_user_id uuid := auth.uid();
    v_inserted integer := 0;
    v_item jsonb;
    v_event_id uuid;
    v_title text;
    v_artist text;
    v_album text;
    v_source text;
    v_started_at timestamptz;
    v_duration_ms bigint;
begin
    if v_user_id is null then
        raise exception 'authentication_required' using errcode = '28000';
    end if;

    if p_events is null or jsonb_typeof(p_events) <> 'array'
       or jsonb_array_length(p_events) > 500 then
        raise exception 'events_must_be_array_of_at_most_500' using errcode = '22023';
    end if;

    for v_item in select value from jsonb_array_elements(p_events)
    loop
        if jsonb_typeof(v_item) <> 'object' then
            raise exception 'event_must_be_object' using errcode = '22023';
        end if;

        v_event_id := (v_item->>'event_id')::uuid;
        v_title := btrim(coalesce(v_item->>'track_title', ''));
        v_artist := btrim(coalesce(v_item->>'artist_name', ''));
        v_album := nullif(btrim(coalesce(v_item->>'album_name', '')), '');
        v_source := btrim(coalesce(v_item->>'source_app', ''));
        v_started_at := (v_item->>'started_at')::timestamptz;
        v_duration_ms := coalesce((v_item->>'duration_ms')::bigint, 0);

        if v_title = '' or length(v_title) > 240
           or length(v_artist) > 240
           or length(coalesce(v_album, '')) > 240
           or length(v_source) > 160
           or v_duration_ms < 0 or v_duration_ms > 86400000 then
            raise exception 'invalid_listening_event' using errcode = '22023';
        end if;

        insert into public.rmusence_listening_events(
            user_id, event_id, track_title, artist_name, album_name,
            source_app, started_at, duration_ms
        ) values (
            v_user_id, v_event_id, v_title, v_artist, v_album,
            v_source, v_started_at, v_duration_ms
        )
        on conflict (user_id, event_id) do nothing;

        if found then
            v_inserted := v_inserted + 1;
        end if;
    end loop;

    return v_inserted;
end;
$fn$;

revoke all on function public.rmusence_sync_listening_events(jsonb) from public, anon;
grant execute on function public.rmusence_sync_listening_events(jsonb) to authenticated;

-- Extend the existing account-data deletion RPC to remove the event ledger too.
create or replace function public.rmusence_delete_my_cloud_data()
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public
as $fn$
declare
    v_user_id uuid := auth.uid();
begin
    if v_user_id is null then
        raise exception 'authentication_required' using errcode = '28000';
    end if;

    delete from public.rmusence_listening_events where user_id = v_user_id;
    delete from public.rmusence_library_tracks where user_id = v_user_id;
    delete from public.rmusence_user_settings where user_id = v_user_id;
    delete from public.rmusence_user_listening_stats where user_id = v_user_id;
    delete from public.rmusence_global_users where user_id = v_user_id;

    return jsonb_build_object('deleted', true);
end;
$fn$;

revoke all on function public.rmusence_delete_my_cloud_data() from public, anon;
grant execute on function public.rmusence_delete_my_cloud_data() to authenticated;
