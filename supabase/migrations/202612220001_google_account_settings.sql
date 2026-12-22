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
