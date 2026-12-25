-- Free-tier legacy Firestore chat push relay.
-- Cloud Functions are not used; Supabase Cron polls recently updated chats.
-- No existing Firestore documents or user data are changed by this migration.

create schema if not exists extensions;
create extension if not exists pg_net with schema extensions;
create extension if not exists pg_cron with schema pg_catalog;

create table if not exists public.legacy_push_state (
  id integer primary key check (id = 1),
  last_created_at text not null,
  last_document_name text,
  lock_until timestamptz
);
alter table public.legacy_push_state enable row level security;
revoke all on public.legacy_push_state from anon, authenticated;
grant all on public.legacy_push_state to service_role;

create table if not exists public.legacy_push_deliveries (
  message_path text not null,
  token_hash text not null,
  status text not null check (status in ('sent', 'invalid_token')),
  delivered_at timestamptz not null default now(),
  primary key (message_path, token_hash)
);
create index if not exists legacy_push_deliveries_delivered_at_idx
  on public.legacy_push_deliveries (delivered_at);
alter table public.legacy_push_deliveries enable row level security;
revoke all on public.legacy_push_deliveries from anon, authenticated;
grant all on public.legacy_push_deliveries to service_role;

create table if not exists public.legacy_push_chat_cursors (
  chat_id text primary key,
  last_created_at text not null,
  last_document_name text
);
alter table public.legacy_push_chat_cursors enable row level security;
revoke all on public.legacy_push_chat_cursors from anon, authenticated;
grant all on public.legacy_push_chat_cursors to service_role;

insert into public.legacy_push_state (id, last_created_at)
values (
  1,
  to_char((now() - interval '30 seconds') at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"')
)
on conflict (id) do nothing;

create or replace function public.verify_legacy_push_cron_secret(candidate text)
returns boolean
language sql
security definer
set search_path = ''
as $$
  select coalesce(exists (
    select 1 from vault.decrypted_secrets
    where name = 'legacy_push_cron_secret'
      and decrypted_secret = candidate
  ), false);
$$;
revoke all on function public.verify_legacy_push_cron_secret(text) from public, anon, authenticated;
grant execute on function public.verify_legacy_push_cron_secret(text) to service_role;

create or replace function public.acquire_legacy_push_lock()
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  acquired boolean := false;
begin
  update public.legacy_push_state
  set lock_until = now() + interval '4 minutes'
  where id = 1 and (lock_until is null or lock_until < now())
  returning true into acquired;
  return coalesce(acquired, false);
end;
$$;
revoke all on function public.acquire_legacy_push_lock() from public, anon, authenticated;
grant execute on function public.acquire_legacy_push_lock() to service_role;

create or replace function public.release_legacy_push_lock()
returns void
language sql
security definer
set search_path = ''
as $$
  update public.legacy_push_state set lock_until = null where id = 1;
$$;
revoke all on function public.release_legacy_push_lock() from public, anon, authenticated;
grant execute on function public.release_legacy_push_lock() to service_role;

do $$
begin
  if not exists (select 1 from vault.decrypted_secrets where name = 'legacy_push_project_url') then
    perform vault.create_secret('https://jazewxhaendzxqqnnxyb.supabase.co', 'legacy_push_project_url');
  end if;
  if not exists (select 1 from vault.decrypted_secrets where name = 'legacy_push_publishable_key') then
    perform vault.create_secret('sb_publishable_FvmW77yf0CThwSspVQ-S0w_ogPyCyea', 'legacy_push_publishable_key');
  end if;
  if not exists (select 1 from vault.decrypted_secrets where name = 'legacy_push_cron_secret') then
    perform vault.create_secret(gen_random_uuid()::text || gen_random_uuid()::text, 'legacy_push_cron_secret');
  end if;
end;
$$;

do $$
begin
  if exists (select 1 from cron.job where jobname = 'legacy-firestore-chat-push') then
    perform cron.unschedule('legacy-firestore-chat-push');
  end if;
  perform cron.schedule(
    'legacy-firestore-chat-push',
    '* * * * *',
    $job$
      select net.http_post(
        url := (select decrypted_secret from vault.decrypted_secrets where name = 'legacy_push_project_url') || '/functions/v1/poll-legacy-chat-push',
        headers := jsonb_build_object(
          'Content-Type', 'application/json',
          'apikey', (select decrypted_secret from vault.decrypted_secrets where name = 'legacy_push_publishable_key'),
          'x-cron-secret', (select decrypted_secret from vault.decrypted_secrets where name = 'legacy_push_cron_secret')
        ),
        body := '{}'::jsonb,
        timeout_milliseconds := 15000
      );
    $job$
  );
end;
$$;
