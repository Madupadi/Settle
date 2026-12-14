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

`android/` holds a native Kotlin app that pops your notes and quizzes up **outside** the app, like an alarm clock that picks its own time.

- **Look:** black-and-white outline design, Fraunces headings and Inter text, a dot-in-a-square logo. First launch walks through the idea and the switches pop-ups need; *Review launch* replays it.
- **Coming up:** every note and quiz in the order it will pop. Each card has *Show now* and a menu with Edit, Archive and Delete (Delete asks first and suggests archiving). Archived items live in Settings, where they can be restored or deleted.
- **Notes:** optional title and text. *At set times* pops every day at one or more times; *Do it randomly* pops X times every N days, weeks, months or years inside a From/Until window.
- **Quizzes:** add up to 5 photos, PDFs, Word, PowerPoint or text files (or just type a topic), pick how many questions per pop and when it pops. Questions are written **on the phone** by [Qwen3 1.7B](https://huggingface.co/litert-community/Qwen3-1.7B) (open weights, Apache 2.0) running with Google AI Edge [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM). The model is a one-time 1 GB download from Settings or the quiz editor. Word/PowerPoint/text files and text PDFs are read directly; the words in photos and scanned PDF pages are read on the phone with ML Kit text recognition (Latin script). Phones with 4 GB RAM or more are recommended. Questions are stored on the phone.
- **Home screen:** with *Display over other apps* on, a pop card sits on screen and everything around it is blurred (Android 12+, dimmed on older phones). A due item pops up right after you unlock, or when you close an app and land on the home screen. With *Usage access* on, it waits while another app is open. A small ongoing "ready" notification keeps this watcher alive; you can hide it in Settings.
- Only *Got it* on the card sends it away. Outside taps and Back do nothing. Quiz pops show feedback and an explanation for each answer.
- **Offline and private:** no account or sign-in, and everything stays on the phone. The only internet use is the one-time quiz model download.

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
