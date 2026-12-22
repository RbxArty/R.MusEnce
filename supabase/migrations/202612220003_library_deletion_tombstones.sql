-- Preserve deletion markers so a second device cannot resurrect an old local copy.
alter table public.rmusence_library_tracks
    add column if not exists deleted_at timestamptz;

create index if not exists rmusence_library_tracks_user_deleted
    on public.rmusence_library_tracks(user_id, deleted_at);

-- Storage objects must be removed through the Storage API by the authenticated
-- client before this RPC is called. SQL deletes from storage.objects orphan blobs.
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

    delete from public.rmusence_library_tracks where user_id = v_user_id;
    delete from public.rmusence_user_settings where user_id = v_user_id;
    delete from public.rmusence_user_listening_stats where user_id = v_user_id;
    delete from public.rmusence_global_users where user_id = v_user_id;

    return jsonb_build_object('deleted', true);
end;
$$;

revoke all on function public.rmusence_delete_my_cloud_data() from public, anon;
grant execute on function public.rmusence_delete_my_cloud_data() to authenticated;
