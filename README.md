# nudge

Notes and pop quizzes that find you: they pop up on your Android home screen at surprise moments, like an alarm clock that picks its own time.

- `android/`: the Kotlin app.
- `api/quiz.js`: the quiz service the app calls (Vercel serverless function, Gemini).
- `public/`: a one-page site at https://nudge-gold.vercel.app.

## Android app

- **Look:** black-and-white outline design, Fraunces headings and Inter text, a dot-in-a-square logo. First launch walks through the idea and the switches pop-ups need; *Review launch* replays it.
- **Coming up:** every note and quiz in the order it will pop. Each card has *Show now* and a menu with Edit, Archive and Delete (Delete asks first). Archived items live in Settings, where they can be restored or deleted.
- **Notes:** optional title and text. *At set times* pops every day at one or more times; *Do it randomly* pops X times every N days, weeks, months or years inside a From/Until window.
- **Quizzes:** add up to 5 photos, PDFs, Word, PowerPoint or text files (or just type a topic), pick how many questions per pop and when it pops. Photos and PDFs are sent to the quiz service as they are; Word, PowerPoint and text files are sent as extracted text. The questions are stored on the phone, so quizzes pop up offline.
- **Home screen:** with *Display over other apps* on, a pop card sits on screen and everything around it is blurred (Android 12+, dimmed on older phones). A due item pops up right after you unlock, or when you close an app and land on the home screen. With *Usage access* on, it waits while another app is open.
- Only *Got it* on the card sends it away. Quiz pops show feedback and an explanation for each answer.
- **Private:** no account or sign-in; notes and quizzes stay on the phone. The internet is only used while making a quiz.

Build: `cd android && ./gradlew assembleRelease` (JDK 17, Android SDK 35). The APK is at `android/app/build/outputs/apk/release/app-release.apk`.

## Quiz service

`POST /api/quiz` with `{ topic, tag, count, files: [{ name, mime, data, text }] }` returns `{ title, questions: [{ q, options, answer, explain }] }`. It needs the `GEMINI_API_KEY` environment variable on Vercel (optional `GEMINI_MODEL`, default `gemini-2.5-flash`). The key stays on the server and is never in the app.
