-- Keep Audius catalogue entries in the account library without copying hosted audio.
create table if not exists public.rmusence_library_streams (
    user_id uuid not null references auth.users(id) on delete cascade,
    track_id text not null check (track_id ~ '^audius-[A-Za-z0-9_-]+$'),
    title text not null check (length(title) between 1 and 240),
    artist text not null default '' check (length(artist) <= 240),
    stream_url text not null check (stream_url like 'https://api.audius.co/v1/tracks/%'),
    artwork_url text check (artwork_url is null or artwork_url like 'https://%'),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    primary key (user_id, track_id)
);

create index if not exists rmusence_library_streams_user_updated
    on public.rmusence_library_streams(user_id, updated_at desc);

alter table public.rmusence_library_streams enable row level security;
revoke all on public.rmusence_library_streams from anon;
revoke all on public.rmusence_library_streams from authenticated;

create policy "Users can read their own streaming library"
    on public.rmusence_library_streams for select
    to authenticated using (auth.uid() = user_id);
create policy "Users can add to their own streaming library"
    on public.rmusence_library_streams for insert
    to authenticated with check (auth.uid() = user_id);
create policy "Users can update their own streaming library"
    on public.rmusence_library_streams for update
    to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

grant select, insert, update on public.rmusence_library_streams to authenticated;

create or replace function public.rmusence_touch_library_stream_updated_at()
returns trigger
language plpgsql
set search_path = pg_catalog, public
as $$
begin
    new.updated_at := now();
    return new;
end;
$$;

drop trigger if exists rmusence_library_stream_touch_updated_at
    on public.rmusence_library_streams;
create trigger rmusence_library_stream_touch_updated_at
    before update on public.rmusence_library_streams
    for each row execute function public.rmusence_touch_library_stream_updated_at();
