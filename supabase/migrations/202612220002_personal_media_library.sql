-- Private, account-scoped media library for R.MusEnce.
-- Audio bytes live in a private Storage bucket; metadata is stored separately.
create table if not exists public.rmusence_library_tracks (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    title text not null check (length(title) between 1 and 240),
    artist text not null default '' check (length(artist) <= 240),
    album text check (album is null or length(album) <= 240),
    mime_type text not null,
    storage_path text not null unique,
    updated_at timestamptz not null default now(),
    constraint rmusence_library_track_mime check (
        mime_type in ('audio/mpeg','audio/mp4','audio/aac','audio/flac','audio/wav','audio/x-wav','audio/ogg','audio/opus','audio/webm','audio/3gpp','audio/amr','application/octet-stream')
    )
);

create index if not exists rmusence_library_tracks_user_updated
    on public.rmusence_library_tracks(user_id, updated_at desc);

alter table public.rmusence_library_tracks enable row level security;
revoke all on public.rmusence_library_tracks from anon;
revoke all on public.rmusence_library_tracks from authenticated;

create policy "Users can read their own media library"
    on public.rmusence_library_tracks for select
    to authenticated using (auth.uid() = user_id);
create policy "Users can add to their own media library"
    on public.rmusence_library_tracks for insert
    to authenticated with check (auth.uid() = user_id);
create policy "Users can update their own media library"
    on public.rmusence_library_tracks for update
    to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);
create policy "Users can delete from their own media library"
    on public.rmusence_library_tracks for delete
    to authenticated using (auth.uid() = user_id);

grant select, insert, update, delete on public.rmusence_library_tracks to authenticated;

create or replace function public.rmusence_touch_library_track_updated_at()
returns trigger
language plpgsql
set search_path = pg_catalog, public
as $$
begin
    new.updated_at := now();
    return new;
end;
$$;

drop trigger if exists rmusence_library_track_touch_updated_at
    on public.rmusence_library_tracks;
create trigger rmusence_library_track_touch_updated_at
    before update on public.rmusence_library_tracks
    for each row execute function public.rmusence_touch_library_track_updated_at();

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
    'rmusence-library',
    'rmusence-library',
    false,
    52428800,
    array[
        'audio/mpeg','audio/mp4','audio/aac','audio/flac','audio/wav','audio/x-wav',
        'audio/ogg','audio/opus','audio/webm','audio/3gpp','audio/amr','application/octet-stream'
    ]
)
on conflict (id) do update set
    public = false,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

create policy "Users can read their own media files"
    on storage.objects for select
    to authenticated using (
        bucket_id = 'rmusence-library'
        and (storage.foldername(name))[1] = auth.uid()::text
    );
create policy "Users can upload their own media files"
    on storage.objects for insert
    to authenticated with check (
        bucket_id = 'rmusence-library'
        and (storage.foldername(name))[1] = auth.uid()::text
    );
create policy "Users can update their own media files"
    on storage.objects for update
    to authenticated using (
        bucket_id = 'rmusence-library'
        and (storage.foldername(name))[1] = auth.uid()::text
    ) with check (
        bucket_id = 'rmusence-library'
        and (storage.foldername(name))[1] = auth.uid()::text
    );
create policy "Users can delete their own media files"
    on storage.objects for delete
    to authenticated using (
        bucket_id = 'rmusence-library'
        and (storage.foldername(name))[1] = auth.uid()::text
    );

-- Account deletion also removes the private audio objects, not just metadata.
create or replace function public.rmusence_delete_my_cloud_data()
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, storage
as $$
declare
    v_user_id uuid := auth.uid();
begin
    if v_user_id is null then
        raise exception 'authentication_required' using errcode = '28000';
    end if;
    delete from storage.objects
     where bucket_id = 'rmusence-library'
       and (storage.foldername(name))[1] = v_user_id::text;
    delete from public.rmusence_library_tracks where user_id = v_user_id;
    delete from public.rmusence_user_settings where user_id = v_user_id;
    delete from public.rmusence_user_listening_stats where user_id = v_user_id;
    delete from public.rmusence_global_users where user_id = v_user_id;
    return jsonb_build_object('deleted', true);
end;
$$;

revoke all on function public.rmusence_delete_my_cloud_data() from public, anon;
grant execute on function public.rmusence_delete_my_cloud_data() to authenticated;
