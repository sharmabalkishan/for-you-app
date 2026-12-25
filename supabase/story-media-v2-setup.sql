-- Run only in the existing free Supabase project; no public bucket or client storage grants.
insert into storage.buckets (id,name,public,file_size_limit,allowed_mime_types)
values ('foryou-story-media-v2','foryou-story-media-v2',false,15728640,array['image/jpeg','video/mp4'])
on conflict (id) do nothing;
-- Verify public=false and no permissive storage.objects policy applies to this bucket before deployment.
