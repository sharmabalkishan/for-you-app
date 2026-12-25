-- OPTIONAL deployment step, after QA. Enable pg_cron and pg_net from Supabase integrations first.
-- Store the same newly generated high-entropy STORY_CLEANUP_TOKEN in Edge Function secrets
-- and Supabase Vault (name: story_v2_cleanup_token). Do not store the value in Git.
-- This job only operates on expired V2 story objects; highlights, older stories, accounts and chat are untouched.
select cron.schedule(
  'foryou-story-v2-media-cleanup',
  '17 * * * *',
  $$
  select net.http_post(
    url := 'https://jazewxhaendzxqqnnxyb.supabase.co/functions/v1/story-media-v2?action=cleanup',
    headers := jsonb_build_object(
      'Content-Type','application/json',
      'Authorization','Bearer ' || (select decrypted_secret from vault.decrypted_secrets where name='story_v2_cleanup_token' limit 1)
    ),
    body := '{}'::jsonb
  )
  where exists (select 1 from vault.decrypted_secrets where name='story_v2_cleanup_token')
  $$
);
