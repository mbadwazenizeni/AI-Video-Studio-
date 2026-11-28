-- AI Video Studio — initial schema
-- Profiles, cloud projects, AI jobs, viral templates, usage metering,
-- storage buckets and Row-Level Security for everything.

create extension if not exists pgcrypto;

-- ── Profiles ────────────────────────────────────────────────────────────────
create table if not exists public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  display_name text,
  created_at timestamptz not null default now()
);
alter table public.profiles enable row level security;
create policy "profiles_select_own" on public.profiles for select using (auth.uid() = id);
create policy "profiles_insert_own" on public.profiles for insert with check (auth.uid() = id);
create policy "profiles_update_own" on public.profiles for update using (auth.uid() = id);

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer set search_path = public
as $$
begin
  insert into public.profiles (id, display_name)
  values (new.id, coalesce(new.raw_user_meta_data ->> 'display_name', split_part(new.email, '@', 1)))
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- ── Cloud projects (timeline sync) ─────────────────────────────────────────
create table if not exists public.projects (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  name text not null default 'Untitled',
  spec jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
alter table public.projects enable row level security;
create policy "projects_all_own" on public.projects for all
  using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- ── AI jobs ─────────────────────────────────────────────────────────────────
create table if not exists public.ai_jobs (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  service text not null,
  title text not null default '',
  status text not null default 'queued',
  prompt text not null default '',
  params jsonb not null default '{}'::jsonb,
  input_paths jsonb not null default '[]'::jsonb,
  provider text not null default '',
  provider_job_id text,
  output_url text,
  output_urls jsonb not null default '[]'::jsonb,
  text_output text,
  error text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists ai_jobs_user_created on public.ai_jobs (user_id, created_at desc);
create index if not exists ai_jobs_active on public.ai_jobs (status) where status in ('queued', 'processing');

alter table public.ai_jobs enable row level security;
create policy "ai_jobs_select_own" on public.ai_jobs for select using (auth.uid() = user_id);
create policy "ai_jobs_insert_own" on public.ai_jobs for insert with check (auth.uid() = user_id);
create policy "ai_jobs_update_own" on public.ai_jobs for update using (auth.uid() = user_id);

create or replace function public.touch_updated_at()
returns trigger language plpgsql as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists ai_jobs_touch on public.ai_jobs;
create trigger ai_jobs_touch before update on public.ai_jobs
  for each row execute function public.touch_updated_at();

drop trigger if exists projects_touch on public.projects;
create trigger projects_touch before update on public.projects
  for each row execute function public.touch_updated_at();

-- ── Viral templates (public catalog) ───────────────────────────────────────
create table if not exists public.templates (
  id uuid primary key default gen_random_uuid(),
  slug text unique not null,
  title text not null,
  platform text not null,
  category text not null default '',
  spec jsonb not null default '{}'::jsonb,
  trending_score integer not null default 0,
  created_at timestamptz not null default now()
);
alter table public.templates enable row level security;
create policy "templates_public_read" on public.templates for select using (true);

-- ── Usage metering ──────────────────────────────────────────────────────────
create table if not exists public.usage_events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  service text not null,
  detail jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
alter table public.usage_events enable row level security;
create policy "usage_select_own" on public.usage_events for select using (auth.uid() = user_id);
create policy "usage_insert_own" on public.usage_events for insert with check (auth.uid() = user_id);

-- ── Storage buckets ─────────────────────────────────────────────────────────
insert into storage.buckets (id, name, public)
values ('media-uploads', 'media-uploads', false), ('ai-outputs', 'ai-outputs', false)
on conflict (id) do nothing;

-- Users can only touch their own folder: <uid>/<job>/file
create policy "uploads_insert_own" on storage.objects for insert to authenticated
  with check (bucket_id = 'media-uploads' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "uploads_select_own" on storage.objects for select to authenticated
  using (bucket_id = 'media-uploads' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "uploads_update_own" on storage.objects for update to authenticated
  using (bucket_id = 'media-uploads' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "uploads_delete_own" on storage.objects for delete to authenticated
  using (bucket_id = 'media-uploads' and (storage.foldername(name))[1] = auth.uid()::text);

create policy "outputs_select_own" on storage.objects for select to authenticated
  using (bucket_id = 'ai-outputs' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "outputs_insert_own" on storage.objects for insert to authenticated
  with check (bucket_id = 'ai-outputs' and (storage.foldername(name))[1] = auth.uid()::text);

-- ── Seed viral templates ────────────────────────────────────────────────────
insert into public.templates (slug, title, platform, category, trending_score, spec) values
('tiktok-hook-flip', '3-Second Hook Flip', 'tiktok', 'growth', 98,
 '{"duration_sec": 15, "aspect": "9:16", "hook": "Stop scrolling — this changes everything", "beats": ["Pattern-interrupt visual (0-3s)", "Problem setup (3-6s)", "Reveal / transformation (6-12s)", "CTA + loop point (12-15s)"], "text_style": "beast_pop", "transition": "pixelize", "audio": "trending sound, beat drop on reveal", "hashtags": ["#fyp", "#viral", "#tutorial"]}'::jsonb),
('tiktok-pov-story', 'POV Storytime', 'tiktok', 'story', 92,
 '{"duration_sec": 30, "aspect": "9:16", "hook": "POV: it finally happened…", "beats": ["POV caption + face cam", "Rising action b-roll", "Twist", "Cliffhanger CTA"], "text_style": "tiktok_box", "transition": "fade", "audio": "soft suspense bed", "hashtags": ["#pov", "#storytime"]}'::jsonb),
('reels-glow-up', 'Before / After Glow-Up', 'instagram_reels', 'transformation', 95,
 '{"duration_sec": 12, "aspect": "9:16", "hook": "Wait for it…", "beats": ["Before (3s, desaturated)", "Hard cut on beat", "After (7s, vivid grade)", "Freeze + caption"], "text_style": "viral_bold", "transition": "wipeleft", "audio": "beat-synced trending audio", "hashtags": ["#glowup", "#beforeafter", "#reels"]}'::jsonb),
('shorts-5-things', '5 Things in 30 Seconds', 'youtube_shorts', 'education', 90,
 '{"duration_sec": 30, "aspect": "9:16", "hook": "5 things you didn''t know about X", "beats": ["Hook (0-2s)", "Items 1-5, 5s each, punch-in zoom", "Subscribe sting"], "text_style": "archivo_headline", "transition": "slideup", "audio": "upbeat loop", "hashtags": ["#shorts", "#learn"]}'::jsonb),
('reels-recipe-speedrun', 'Recipe Speedrun', 'facebook_reels', 'food', 88,
 '{"duration_sec": 25, "aspect": "9:16", "hook": "Dinner in 15 minutes", "beats": ["Finished dish tease", "Ingredients flat-lay", "Fast cuts per step", "Plating + bite"], "text_style": "bebas_clean", "transition": "fade", "audio": "fast percussive trending sound", "hashtags": ["#recipe", "#foodreels"]}'::jsonb),
('tiktok-mini-vlog', 'Day in My Life (Mini Vlog)', 'tiktok', 'lifestyle', 86,
 '{"duration_sec": 45, "aspect": "9:16", "hook": "6am in Lilongwe 🌅", "beats": ["Morning shot + timestamp captions", "3-4 activity cuts", "Golden hour moment", "Reflection + question CTA"], "text_style": "minimal", "transition": "dissolve", "audio": "chill afrobeat instrumental", "hashtags": ["#dayinmylife", "#minivlog"]}'::jsonb),
('reels-quote-loop', 'Motivation Quote Loop', 'instagram_reels', 'motivation', 93,
 '{"duration_sec": 8, "aspect": "9:16", "hook": "Read that again.", "beats": ["Cinematic b-roll loop", "Quote typewriter reveal", "Seamless loop point"], "text_style": "quote_serif", "transition": "fade", "audio": "ambient cinematic swell", "hashtags": ["#motivation", "#mindset"]}'::jsonb),
('x-hot-take', 'Hot Take to Video', 'x_landscape', 'commentary', 80,
 '{"duration_sec": 45, "aspect": "16:9", "hook": "Unpopular opinion:", "beats": ["Take stated plainly", "2 supporting cuts", "Counterpoint", "Invite replies"], "text_style": "meme_impact", "transition": "none", "audio": "voice-forward, light bed", "hashtags": []}'::jsonb),
('capcut-beat-dump', 'Beat-Sync Photo Dump', 'capcut', 'photos', 91,
 '{"duration_sec": 12, "aspect": "9:16", "hook": "This month >>", "beats": ["1 photo per beat", "Zoom punch on snare", "Final collage freeze"], "text_style": "neon_glow", "transition": "pixelize", "audio": "120 BPM trending edit audio", "hashtags": ["#photodump", "#capcut"]}'::jsonb),
('shorts-myth-fact', 'Myth vs Fact', 'youtube_shorts', 'education', 87,
 '{"duration_sec": 20, "aspect": "9:16", "hook": "You''ve been lied to about X", "beats": ["Myth (red caption)", "Buzzer SFX + shake", "Fact (green caption)", "Proof clip", "Follow CTA"], "text_style": "viral_bold", "transition": "circleopen", "audio": "tension → resolve sting", "hashtags": ["#mythbusting", "#facts"]}'::jsonb)
on conflict (slug) do nothing;
