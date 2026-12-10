-- Nudge: reminders table with Row Level Security.
-- Run in Supabase Dashboard -> SQL Editor. Safe to run more than once.

create table if not exists public.reminders (
  id uuid primary key default gen_random_uuid(),
  created_at timestamptz not null default now(),
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  text text not null check (char_length(text) between 1 and 280),
  category text not null default 'quote' check (category in ('quote', 'goal', 'self-care'))
);

-- Scheduling and delivery (v2)
alter table public.reminders
  add column if not exists character text not null default 'random'
    check (character in ('random', 'pip', 'mochi', 'sprout', 'bolt')),
  add column if not exists frequency text not null default 'daily'
    check (frequency in ('few_daily', 'daily', 'weekly', 'days')),
  add column if not exists days smallint[] not null default '{}'
    check (days <@ array[0, 1, 2, 3, 4, 5, 6]::smallint[]),
  add column if not exists window_start time not null default '09:00',
  add column if not exists window_end time not null default '21:00',
  add column if not exists quiet_start time,
  add column if not exists quiet_end time,
  add column if not exists paused boolean not null default false,
  add column if not exists last_shown_at timestamptz,
  add column if not exists next_due_at timestamptz;

create index if not exists reminders_user_id_idx on public.reminders (user_id);
create index if not exists reminders_user_due_idx on public.reminders (user_id, next_due_at) where not paused;

alter table public.reminders enable row level security;

drop policy if exists "Users can read their own reminders" on public.reminders;
create policy "Users can read their own reminders"
  on public.reminders for select to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists "Users can add their own reminders" on public.reminders;
create policy "Users can add their own reminders"
  on public.reminders for insert to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists "Users can update their own reminders" on public.reminders;
create policy "Users can update their own reminders"
  on public.reminders for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

drop policy if exists "Users can delete their own reminders" on public.reminders;
create policy "Users can delete their own reminders"
  on public.reminders for delete to authenticated
  using ((select auth.uid()) = user_id);

revoke all on public.reminders from anon;
grant select, insert, update, delete on public.reminders to authenticated;

-- Make the new columns visible to the API right away.
notify pgrst, 'reload schema';
