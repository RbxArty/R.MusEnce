-- Compatibility overload for PostgREST clients that omit null RPC arguments.
-- On first sync p_expected_updated_at is null; PostgREST may resolve the request
-- using only the non-null p_settings key. Keep the two-argument CAS function
-- authoritative for all versioned updates.
create or replace function public.rmusence_compare_and_set_user_settings(
    p_settings jsonb
)
returns table(settings jsonb, updated_at timestamptz)
language sql
security invoker
set search_path = pg_catalog, public
as $fn$
    select *
      from public.rmusence_compare_and_set_user_settings(
          p_settings => p_settings,
          p_expected_updated_at => null::timestamptz
      );
$fn$;

revoke all on function public.rmusence_compare_and_set_user_settings(jsonb) from public, anon;
grant execute on function public.rmusence_compare_and_set_user_settings(jsonb) to authenticated;

notify pgrst, 'reload schema';
