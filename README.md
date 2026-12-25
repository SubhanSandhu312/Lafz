# Lafz (لفظ): an AI keyboard for Android

A keyboard that knows who you are writing to. It rewrites, corrects and softens messages, moves between Roman Urdu,
Urdu and English, fixes and writes code, and works inside every app. A student project for a Mobile Development lab.

**Get it:** https://lafz-keyboard.vercel.app (Android 8 or newer)

**How it was made, step by step, with the code explained:** [LAFZ-STORY.md](LAFZ-STORY.md)

## What it can do

- **Write:** three better versions of a message, grammar, a softer tone, a message from a rough idea, simple explanations
- **Languages:** English, Roman Urdu, Urdu, Punjabi, Pashto and more, each with its own keys
- **Your keyboard:** swap keys, change sizes, 28 looks, versions to go back to, saved with your account
- **Your old keyboard:** copy its shape from a list or from a screenshot
- **Learning:** notices which keys you miss and offers a tiny fix to try. It can be switched off
- **Code:** fix my code, write code, explain code
- **Safety:** warns about rude messages and scams, and switches itself off in password boxes and banking apps

## Run it

1. Open this folder (`SmartKeyboard`) in Android Studio and let Gradle sync.
2. Check that `local.properties` holds the keys (it is git-ignored, so every team member adds their own copy):

   ```
   GEMINI_KEY_1=...
   GEMINI_KEY_2=...
   GEMINI_KEY_3=...
   GEMINI_KEY_4=...
   OPENROUTER_API_KEY=...
   OPENROUTER_MODEL=openrouter/free
   OPENROUTER_BASE_URL=https://openrouter.ai/api/v1
   ```
3. Run on a phone or emulator with Android 8.0 or newer, then follow the two setup steps in the app.

> Without `SERVER_URL` the keys are compiled into the APK, and anyone with the APK can extract them. Use that build
> only on your own phones. For an APK that others install, follow the next part.

## Accounts, admin site and the APK for others

```
app  ->  backend/ (Node, Express)  ->  MongoDB Atlas
                |                 \->  Gemini, OpenRouter
         frontend/ admin site
```

Only the server knows the database password and the AI keys. They are in `backend/.env`, which git ignores.

**On this PC** (inside `backend/`):

```
npm install
npm run admin      choose the admin email and password, once
npm start          http://localhost:8787 is the site, /admin/ the admin site
npm test           checks the server on a throwaway database
```

**Online:** https://lafz-keyboard.vercel.app (Vercel project `lafz-keyboard`, in Mumbai beside the database).
The home page is the public site, the admin site is at `/admin/`. To set it up again somewhere else:

1. In Atlas, Network Access: allow `0.0.0.0/0`, because the host has no fixed address.
2. In `backend/`: `npm run site` (copies `frontend/` in), then `npx vercel login` and `npx vercel --prod`.
3. In the Vercel project settings add the values of `.env` (all except `DNS_SERVERS`), then deploy again.
4. Put the address in `local.properties` as `SERVER_URL=https://...` and run `gradlew assembleRelease`.
   The APK is `app/build/outputs/apk/release/app-release.apk`. With `SERVER_URL` set it holds no AI keys.
   (`-Pmine` keeps them as a fallback for when the server is away. Use it only for your own phone, never share that APK.)

Stored per user: name, email, scrambled password (scrypt), look, keyboard arrangement, phone model, Android and app version, and counts of
logins, openings and AI uses. Typed text, history and people never reach the database.

## Publish a new version

1. Add it at the top of `versions.json`, with a higher `code`.
2. `python scripts/release.py` builds and checks the app, pushes the code, publishes the release and updates the website.
   With `--check` it publishes nothing.

Phones ask the server for the newest version and offer it to the user. Updates must be signed with the same key as the
app on the phone, so keep a private copy of `~/.android/debug.keystore`.

## How it is built

| Layer in the report | Code |
|---|---|
| 1. Input | `ime/` keyboard, seven layouts, voice, clipboard. `AssistActivity` for selected text, shared pictures and the bubble |
| 2. Context | `engine/Context.kt` app-aware mode and sensitive-field guard. `Graph.contactFor` tone per person |
| 3. Intelligence | On the phone: `engine/` (tone, scams, Roman Urdu, maths, predictions). In the cloud: `ai/` |
| Looks | `ui/theme/KeyboardTheme.kt` (28 looks), `ui/theme/Backdrop.kt` (pictures and motion, drawn in code) |
| Own keyboard | `ime/Board.kt`, `ime/OldKeyboard.kt`, `engine/SlipLearner.kt`, `data/Boards.kt`, `ui/screens/Board.kt` |
| Updates | `data/Updates.kt`, `ui/screens/Update.kt`, `backend/src/latest.js` |
| Website | `frontend/`, with looks and pictures taken from the app by `scripts/site-assets.py` |
| Accounts | `data/Account.kt`, `ui/screens/Account.kt`, `ui/screens/Permissions.kt`, server in `backend/src` |
| 4. Storage | `data/Store.kt` SQLite, with personal columns encrypted by a key in the Android Keystore |

**AI order:** four Gemini keys in rotation, a second Gemini model if the first is overloaded, one more go at the first, then OpenRouter.
A key that hits its limit rests for a minute.

## Tests

```
gradlew testDebugUnitTest                                   logic and screenshots (pictures land in app/build/shots)
gradlew testDebugUnitTest -Plive=1 --tests "*LiveAiTest"    every AI feature against the real services
```

## Credits

Fonts: Bricolage Grotesque, Figtree, Lexend and Noto Nastaliq Urdu (SIL Open Font License, texts in `assets/licenses`).
Icons: Lucide (ISC). Word lists: derived from FrequencyWords by Hermit Dave (CC BY-SA 4.0). Exchange rates: open.er-api.com.
The GIF stickers and the app icon were drawn for this project.
