# Nudge 👀

Reminders that surprise you: no schedule, no robotic alerts, just the sayings and goals you care about, delivered by a cheeky little character at random.

Pip, a round blob drawn in inline SVG, pops in from a random edge of the screen with a reminder. Tap anywhere to dismiss.

## Features
- **Try it now**: Pip appears within 5 seconds, no login needed.
- **Start Nudging**: random gap between a min and max you choose (default 5–30 min), plus **Demo speed** (15–45 s).
- **Keep screen on**: uses the Screen Wake Lock API.
- **15 built-in sayings**, plus your own reminders (add / edit / delete) saved in Supabase after email sign-in.

## Stack
Vite + vanilla JS, Supabase (Database + Auth), deployed on Vercel.

## Run locally
```bash
npm install
npm run dev
```

## Supabase setup
Run [`supabase/schema.sql`](supabase/schema.sql) once in the Supabase SQL Editor. It creates the `reminders` table (`id, created_at, user_id, text, category`) with Row Level Security so each user can only read and change their own rows.

The app only uses the **public publishable key** (see `.env.example`). Never put the secret key in this app.

For email confirmation links to return to the app, set **Authentication → URL Configuration → Site URL** to your deployed URL.
