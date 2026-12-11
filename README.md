# Nudge 👀

Reminders that surprise you: no schedule, no robotic alerts, just the sayings and goals you care about, delivered by a cheeky little character at random.

Live: https://nudge-gold.vercel.app

## Features
- **Try it now**: a pixel character pops in within 5 seconds with a built-in saying. No login needed.
- **Pixel pals**: Pip, Mochi, Sprout and Bolt, drawn in code. They hop in from a random edge with step-based animation, land at a random spot, and type the reminder letter by letter in a pixel font. Optional blip sound (off by default).
- **Dismiss**: tap the character (pixel poof + goodbye line) or the small ✕. It never blocks the app; after ~10s ignored it wiggles and pokes once.
- **Your reminders** (sign-in needed only when saving): text, kind, character or random, frequency (a few times a day, once a day, once a week, chosen days), allowed time window and optional quiet hours. Edit, pause, delete, and see when each was last shown.
- **Scheduling** (device local time): on open, due reminders show longest-waiting first, 3 seconds apart, one character at a time. While open, each reminder pops at a random time inside its rules, never in quiet hours, at most as often as its schedule, and not within 2 minutes of a dismissal.
- **Start Nudging**: built-in sayings at a random gap (default 5–30 min). Demo speed (15–45 s) also mixes in your active reminders.
- **Keep screen on** (Screen Wake Lock) and an installable **PWA** that works offline for built-in sayings.

## Android app

`android/` holds a native Kotlin app that pops your notes up **outside** the app, like an alarm clock that picks its own time.

- Write a note, pick a spirit animal and how often it comes back: X times every N days, weeks, months or years (once a day, every 3 days, once a month, twice a year...). Optional allowed hours. Notes are stored on the phone.
- **Spirit animals:** realistic side-view honey badger, lion, elephant, giraffe and cheetah rendered as translucent spirits of light in the theme colour: a soft aura, glowing edge, wisps drifting through the body, feet dissolving into mist, a misty trail and rising motes, with a slow float and breathing. The static glow is pre-rendered once per size so animation stays cheap. Outlines adapted from public-domain (CC0) PhyloPic silhouettes, see `android/ANIMALS-CC0.txt`.
- **Colour themes:** the round swatch at the top of Home opens Settings: Ember (dark, deep red), Sand (light beige and terracotta) or Royal (light, royal blue). The spirits glow in the theme colour. Text is set in Manrope.
- Close the app. A random time inside each period is chosen and an alarm (10-minute window, no exact-alarm permission) wakes Nudge, also after reboot.
- **Home screen:** with *Display over other apps* on, a square note sits on screen and everything around it is blurred (Android 12+, dimmed on older phones). A due note pops up right after you unlock, or when you close an app and land on the home screen. With *Usage access* on, it waits while another app is open. A small ongoing "ready" notification keeps this watcher alive; you can hide it in Settings.
- **Lock screen (optional, off by default, in Settings):** with notifications and *full-screen notifications* allowed, the note appears over the lock screen the same way, or as a lock-screen notification. When off, notes wait for the unlock.
- Only tapping the note sends it away (the spirit bursts into sparks). Outside taps and Back do nothing. *Open my notes* on the note jumps to the notes list.
- **My notes:** edit any part of a note, pause, archive (kept, never pops up) or restore, and delete.
- **Offline and private:** no account, no sign-in, no internet permission. Everything stays on the phone.

Build: `cd android && ./gradlew assembleRelease` (JDK 17, Android SDK 35). The APK is at `android/app/build/outputs/apk/release/app-release.apk`.

## Stack
Vite + vanilla JS, Supabase (Database + Auth), deployed on Vercel.

## Run locally
```bash
npm install
npm run dev
```

## Supabase setup
Run [`supabase/schema.sql`](supabase/schema.sql) once in the Supabase SQL Editor. It creates the `reminders` table (`id, created_at, user_id, text, category`, plus scheduling columns `character, frequency, days, window_start, window_end, quiet_start, quiet_end, paused, last_shown_at, next_due_at`) with Row Level Security so each user can only read and change their own rows.

The app only uses the **public publishable key** (see `.env.example`). Never put the secret key in this app.

For email confirmation links to return to the app, set **Authentication → URL Configuration → Site URL** to your deployed URL.
