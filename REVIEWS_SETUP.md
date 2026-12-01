# Ratings & Reviews – online database setup (Supabase, free)

Reviews already work without this: they are stored on each phone only.
Do these steps when you want everyone to see each other's reviews.

## 1. Create the project
1. Go to https://supabase.com, sign in, click **New project** (free plan is enough).
2. Open **SQL Editor**, paste the SQL below and press **Run**.

```sql
create table if not exists public.reviews (
  id           uuid primary key default gen_random_uuid(),
  package_name text not null,
  device_id    text not null,
  user_name    text not null default 'Nox user',
  rating       int  not null check (rating between 1 and 5),
  comment      text not null default '' check (char_length(comment) <= 500),
  app_version  text not null default '',
  created_at   timestamptz not null default now(),
  unique (package_name, device_id)          -- one review per phone per app (editable)
);

create index if not exists reviews_package_idx on public.reviews (package_name, created_at desc);

alter table public.reviews enable row level security;

-- Anyone can read reviews
create policy "reviews are public" on public.reviews
  for select using (true);

-- Anyone with the app can add a review
create policy "anyone can add" on public.reviews
  for insert with check (rating between 1 and 5);

-- Needed so a phone can edit its own review (upsert)
create policy "anyone can update" on public.reviews
  for update using (true) with check (rating between 1 and 5);
```

## 2. Put the keys in the app
Open `app/src/main/java/com/nox/store/data/repository/ReviewConfig.kt` and fill in:

```kotlin
const val SUPABASE_URL: String = "https://YOUR-PROJECT.supabase.co"
const val SUPABASE_ANON_KEY: String = "eyJhbGciOi..."   // the "anon public" key
```

Both are in Supabase **Project Settings → API**. The anon key is safe to ship in an app
(security comes from the policies above). Never put the `service_role` key in the app.

Build again — the "Saved on this device" note disappears and reviews go online.

## Notes
- Moderation: delete bad reviews from Supabase **Table Editor → reviews**.
- If the internet/database fails, the app falls back to local reviews automatically.
- Limitation: reviews are tied to an anonymous device id, not a login. For stronger
  protection against fake reviews later, add Supabase Auth and change the policies to
  `auth.uid()`.
