-- Nudge: reminders table with Row Level Security.
-- Run once in Supabase Dashboard -> SQL Editor.

create table if not exists public.reminders (
  id uuid primary key default gen_random_uuid(),
  created_at timestamptz not null default now(),
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  text text not null check (char_length(text) between 1 and 280),
  category text not null default 'quote' check (category in ('quote', 'goal', 'self-care'))
);

create index if not exists reminders_user_id_idx on public.reminders (user_id);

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
