# LinkedIn Agent (Android)

An Android app that runs the workflow of
[github.com/pedrambuilds/linkedin-agent-skill](https://github.com/pedrambuilds/linkedin-agent-skill)
on your phone. The repo is the source of truth: its eleven skills, 21 hook formulas, 100-point
profile rubric, voice file and humanizer are bundled and used as-is (copied at commit
`f919996da17c6243432e77fb22ade7cd1efa93d9`, MIT license).

The app writes with you. It never posts, comments, messages or automates the LinkedIn UI.
Every draft is copied and pasted by you, which is exactly what the repo requires.

## Download and install

[**Download the APK (v1.5.0)**](https://github.com/meysam8498/linkedin-agent-android/releases/download/v1.5.0/linkedin-agent-release.apk)

1. Open the download link on your Android phone.
2. Open the file. If Android asks, allow install from this source.
3. Install the app and open it.

The file is a signed release build of about 5.7 MB. It needs Android 8.0 or newer. See
[Releases](https://github.com/meysam8498/linkedin-agent-android/releases) for all builds.
SHA-256 (v1.5.0): `81d9107e6cbc1f2ce1540efcb2db13dd3f8cf3218dc6927dc0f63db1c705407a`

> Release signing: the release APK is signed with a key kept outside git. Any later build
> signed with the same key can update it in place. A fork without the key falls back to the
> Android debug key, so it cannot update this release over an older install.

## Desktop app (Windows and Linux)

The same workflows now also run on a computer. The desktop app reuses the Kotlin core of the
Android app (prompts, repo skills, humanizer, token saver, LLM client, LinkedIn sign-in, backup
format) and has its own Compose Desktop UI and file-based storage.

Build both packages on any computer with JDK 17+ (JDK 21 used here):

```bash
./gradlew :desktop:test            # 12 desktop tests (8 logic, 4 Compose UI)
./gradlew :desktop:desktopDist     # Linux and Windows packages
```

Output: `desktop/build/dist/linkedin-agent-desktop-linux.tar.gz` and
`desktop/build/dist/linkedin-agent-desktop-windows.zip`. Both contain one runnable jar and a
launcher (`linkedin-agent.sh` or `linkedin-agent.bat`). Java 17 or newer must be installed.

What the desktop app does:

- all eleven workflows, including the two-step Post flow with hooks;
- local humanizer, drafts screen (search, pin, rename, delete), post log (edit, delete, Markdown
export), token dashboard with humanizer score history;
- save a carousel as a 1080×1350 PDF, and save the weekly plan as an `.ics` calendar file;
- local model servers: pick **Ollama** or **LM Studio** in Settings. No API key, no cloud call,
  and no fallback to a cloud provider;
- five languages (English, Persian, Spanish, Arabic, French) and right-to-left layout, read from
the same Android string files;
- backup and restore, in the same format as the Android app, with optional password encryption;
- LinkedIn sign-in through the browser: open the sign-in page, then paste the redirect URL back
  in Settings to finish.

Secrets (LLM key, LinkedIn secret, token) use the operating system protection when it is
available: Windows DPAPI for the current user, Linux libsecret (`secret-tool`), or macOS Keychain
(`security`). When no keychain tool is found, they fall back to a JSON file with owner-only
permissions where the OS supports it, not the Android Keystore. Old plain secret files are moved
to the keychain automatically. Data folder: `~/.linkedin-agent/desktop` (change it with
`-Dlinkedinagent.dataDir=/some/folder`).

Desktop limits: no home-screen widget, no weekly reminder and no crash upload.

## What is new in the next version (not released yet)

- Local models on desktop: Ollama and LM Studio presets (no key, no cloud, no cloud fallback).
- Desktop carousel PDF export, and weekly plan calendar export (`.ics`) on Android and desktop.
- Desktop secrets protected by the OS keychain or DPAPI when available.
- Humanizer score history in Settings (last 30 drafts).
- Spanish UI fully translated; a test now fails if any language is missing a key or is left in
  English.
- Golden prompt snapshot tests for every workflow, and an upstream skill sync check
  (`scripts/check-upstream-skills.sh`) with a weekly GitHub Actions job.
- Compiler warnings fixed and Gradle 10 deprecation warnings removed.

## What is new in 1.5.0

- Stop button for a live model request. Partial text is dropped and saved inputs stay.
- Token dashboard with totals by workflow and by provider. Large totals show correctly.
- Drafts screen: search, pin, rename, delete and clear all drafts.
- Safer restore: a preview dialog before data changes, plus optional password encryption for backups.
- Weekly plan reminder each Monday at 09:00, and a home-screen weekly plan widget.
- Opt-in hosted crash reports through a Sentry-compatible DSN.
- Test all free providers button in Settings.
- Accessibility labels and heading semantics on main screens.
- Arabic and French UI added. Some less common strings use English fallback.
- Compose UI smoke tests and a release workflow that checks the README checksum.
- Play Store readiness notes and a privacy policy in `docs/`.

## What is new in 1.4.0

- Localized strings for the token usage dashboard, crash log, and feedback regeneration in English, Persian and Spanish.
- Offline autosave now keeps feedback text across restarts.
- Crash log entries include device and Android version details.
- Unit tests for draft serialization, restore and token usage totals.

## What is new in 1.3.0

- Token usage dashboard: estimated tokens sent are tracked and shown in Settings.
- Regenerate with feedback: add feedback and regenerate a result.
- Retry a failed run from the workflow screen.
- Backup and restore now include saved drafts.
- Spanish UI language added.
- More languages support.

## What is new in 1.2.0

- Dark mode toggle: choose system, light or dark theme in Settings; the choice is saved.
- Crash log: uncaught errors are saved locally; view, clear and share them from Settings.
- CSV export of the post log, plus a Share button.
- Update check: a banner on Home shows when a newer GitHub release is available.
- R8 minification and resource shrinking: release APK is about 5.7 MB (down from 10.2 MB).
- CI now runs lint, unit tests, a debug build and a release build on each push.

## What is new in 1.1.0

- Signed release APK with a fixed release key, so Android can update it in place.
- Drafts: the inputs and the last result of each workflow are saved on the phone.
- Post log screen: view, edit, delete and export entries as Markdown.
- Share target: send text from another app to the app, then pick a workflow.
- Backup and restore of profile context, voice file, LLM base URL and model, token saver
  setting and post log. API keys, the LinkedIn secret and tokens are never exported.
- Voice file can be built again from three posts in Settings.
- Real LinkedIn token check: refresh near expiry, clear rejected tokens, and show reconnect
  or refresh-failed messages on Home and Settings.
- Free no-key providers fall back to the next free preset after a rate limit.
- Large-prompt warning with a rough token estimate before sending.
- Live output while the model writes; the final result is still parsed and humanized.
- GitHub Actions workflow runs the unit tests and builds a debug APK on each push to main.

## What the app does

| Repo command | In the app | Where it runs |
| --- | --- | --- |
| `/li-post` | **Post**: step 3 gives three hooks from the 21 formulas, you pick one, step 4 writes the post, the humanizer cleans and scores it | LLM + local humanizer |
| `/li-comment` | **Comment**: two comments from two different moves | LLM + local humanizer |
| `/li-reply` | **Reply**: comments sorted into LEAD, QUESTION, PEER, PUSHBACK, FAN, NOISE, then replies | LLM + local humanizer |
| `/li-profile` | **Profile score**: 10-part rubric out of 100, then rewrites that cost the most | LLM + local humanizer |
| `/li-plan` | **Weekly plan**: posts per day, time, hook number, and ten people | LLM |
| `/li-human` | **Humanizer**: characters, punctuation, stock words and filler out; five checks scored | On the phone, no network |
| `/li-carousel` | **Carousel**: slide copy, cover, post text, plus a 1080×1350 PDF you can share | LLM + local PDF |
| `/li-repurpose` | **Repurpose**: one long piece into a week of posts | LLM + local humanizer |
| `/li-dm` | **Outreach (DM)**: connection note with its character count, first message, two follow-ups | LLM + local humanizer |
| `/li-inbox` | **Inbox**: BUY, JOB, PEER, FAVOR, BOT, with the replies worth sending | LLM + local humanizer |
| `/li-audit` | **Post audit**: engagement rate, talk ratio, reach, what to stop | LLM |

Two behaviours follow the repo exactly:

- **Nothing is invented.** Prompts tell the model to write `[your number]` instead of making up
  a number, client or result.
- **Nothing is published.** `Mark as posted` writes a local `log.md`-style entry
  (date, hook, first line). The weekly plan reads it so it does not repeat the last two weeks.

The humanizer is a Kotlin port of `skills/li-human/humanizer.py`. It removes hidden characters,
em dashes, curly quotes, about a hundred stock words and filler, then scores BURSTINESS,
SPECIFICITY, SLOP DENSITY, FINGERPRINT and VOICE with the same thresholds. It is not an AI
detector and the app says so.

## LinkedIn access, and what is assisted

The app uses LinkedIn's official **Sign In with LinkedIn using OpenID Connect** only:
`openid profile email`, authorization code flow, token exchange, refresh when LinkedIn issues a
refresh token, and `/v2/userinfo`.

**Why some steps are assisted by design:**

| Step | How it works | Why |
| --- | --- | --- |
| Publish a post, comment, reply, carousel, DM | The app prepares the text, you copy it into LinkedIn | The repo's rule is "the skills write, you paste"; LinkedIn's terms forbid automation of posting, commenting and messaging, and accounts get restricted |
| Sort your own comments / inbox / analytics | You paste the text or numbers once | There is no self-serve LinkedIn API for reading a member's posts, comments, inbox or connections; `r_member_social`, connections and messaging access are restricted partner products |
| Your headline and current position | Asked once in onboarding or Settings | `/v2/userinfo` returns `sub`, `name`, `given_name`, `family_name`, `picture`, `locale` and optionally `email`; it does not return headline or experience. The legacy profile APIs need restricted access |

No scraping, no WebView automation, no password storage. Tokens and secrets are encrypted with
a key in the Android Keystore (AES-256-GCM). Access tokens last 60 days; the app refreshes 5
minutes before expiry, uses the refresh token when present, clears an invalid token, and falls
back to a still-valid token on a network error.

## Project layout

```
build.gradle.kts                  root build file
settings.gradle.kts
gradle.properties
gradle/libs.versions.toml         version catalog (AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00)
gradle/wrapper/                   Gradle 9.9.4 wrapper
app/build.gradle.kts              compileSdk 37.2 (compileSdk 37 + minor 2), targetSdk 37, minSdk 26
app/proguard-rules.pro
app/src/main/AndroidManifest.xml
app/src/main/res/values/strings.xml        English UI
app/src/main/res/values-fa/strings.xml     Persian UI
app/src/main/res/values/themes.xml, colors.xml
app/src/main/res/drawable/ic_launcher_foreground.xml
app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
app/src/main/res/xml/file_paths.xml        FileProvider for the carousel PDF
app/src/main/resources/skills/li-*/SKILL.md  the repo's skill instructions (prompts)
app/src/main/resources/skills/li-post/voice-template.md
app/src/main/resources/repo/hooks.json       21 hook formulas
app/src/main/resources/repo/rubric.json      100-point profile rubric
app/src/main/resources/repo/words.json       humanizer word lists
app/src/main/java/app/linkedinagent/
  LinkedInAgentApp.kt             Application + AppContainer
  AppContainer.kt                 manual dependency container
  core/Humanizer.kt               port of humanizer.py
  core/HumanizerModels.kt
  core/HumanizerData.kt
  core/RepoAssets.kt              reads the bundled repo files
  core/TokenSaver.kt              local prompt compaction before sending (no network)
  net/Llm.kt                      LlmClient interface, LlmConfig, typed errors
  net/LlmPresets.kt               free provider presets (keyed and keyless)
  net/OpenAiCompatibleClient.kt   the only place that calls an LLM
  net/RetryPolicy.kt              429/5xx retry rule
  linkedin/LinkedInConfig.kt      scopes, endpoints, token policy
  linkedin/LinkedInOAuth.kt       authorize URL + deep-link callback parser
  linkedin/LinkedInApiClient.kt   token exchange, refresh, /v2/userinfo
  linkedin/LinkedInAuthManager.kt sign-in, refresh, disconnect
  data/SecureStore.kt             Android Keystore encryption
  data/SettingsRepository.kt
  data/TokenRepository.kt
  data/LogRepository.kt           local post log
  data/DraftRepository.kt         saved workflow inputs and results
  data/BackupRepository.kt        backup and restore of non-secret data
  workflow/WorkflowCatalog.kt     the eleven workflows and their inputs
  workflow/RepoCatalog.kt         hooks and rubric loaders
  workflow/PromptBuilder.kt       skill text + profile context + JSON contract
  workflow/ResultParser.kt
  workflow/PlanCalendar.kt        weekly plan text to .ics calendar events
  workflow/WorkflowEngine.kt      hook step, post step, local humanizer, voice builder
  ui/MainActivity.kt              single activity, Compose, RTL + language switching
  ui/MainViewModel.kt
  ui/WorkflowViewModel.kt
  ui/HomeScreen.kt, OnboardingScreen.kt, WorkflowScreen.kt, SettingsScreen.kt
  ui/LogScreen.kt, ShareScreen.kt  post log and shared-text picker
  ui/PlanCalendarExport.kt        writes the plan .ics and opens the share sheet
  ui/Components.kt, HumanizerText.kt, ErrorMessages.kt, LocaleHelper.kt, CarouselPdf.kt
  ui/theme/Theme.kt
app/src/test/java/app/linkedinagent/  unit tests (76)
app/src/androidTest/java/app/linkedinagent/  Compose UI smoke tests
desktop/build.gradle.kts          desktop app (Compose Desktop), shares core files from app/
desktop/src/main/kotlin/          desktop UI, file storage, CarouselPdf, OsSecretStore, platform helpers
desktop/dist/linux, windows      launchers for the packaged builds
desktop/src/test/kotlin/          desktop tests (8 logic + 5 feature + 1 golden prompt + 4 Compose UI)
desktop/src/test/resources/prompt-golden/  golden prompt snapshots
oauth-redirect/index.html        static redirect page for LinkedIn
docs/real-device-test.md         steps to test on a real phone with real accounts
.github/workflows/android.yml    CI: unit tests and debug build on each push
.github/workflows/desktop.yml    CI: desktop tests and packages on Linux and Windows
.github/workflows/upstream-sync.yml  weekly check for upstream skill changes
scripts/check-upstream-skills.sh  compares bundled skills with the pinned upstream commit
```

## Setup

### 1. Create the LinkedIn developer app

**A personal LinkedIn account cannot create an app on its own.** LinkedIn asks for a
**LinkedIn Company Page** when you create an app, and the Page is tied to that app for good.
The Page is free. You do not need a company, a business email or a paid product.

1. **Create the Page first.** In LinkedIn, open **For Business** → **Create a Company Page**,
   or go to <https://www.linkedin.com/company/setup/new/>. Pick a Page type (for example
   *Small business*), enter any name and your profile as the Page admin, and publish it.
   Note: the Page URL name is permanent.
2. **Create the app.** Open <https://developer.linkedin.com> → **My apps** → **Create app**.
   Fill in the app name, the **LinkedIn Page** you just made, a privacy policy URL, and an
   app logo. Then accept the terms.
3. In **Products**, add **Sign In with LinkedIn using OpenID Connect**. That product grants
   `openid`, `profile` and `email` (the only scopes this app asks for). It is self-serve and
   usually activates right away.
4. In **Auth**, copy the **Client ID** and **Primary Client Secret**.
5. Add an **Authorized redirect URL**. LinkedIn requires an absolute HTTPS URL with no
   fragment. A static page is enough; the app has one in `oauth-redirect/index.html`.

Note: a new app starts in **Development mode**. In that mode, only app admins listed under
**Settings → App admins** can sign in. For your own account that is enough: add your profile
as an app admin, or check that the Page admin who created the app is already listed.

### 2. Host the redirect page

Publish `oauth-redirect/index.html` anywhere over HTTPS (GitHub Pages, Netlify, your site).
Use its URL, for example `https://your-name.github.io/linkedin-agent/oauth-redirect/`, as the
Authorized redirect URL in LinkedIn and as the **Redirect URL** in the app.

The page takes `code` and `state` from the query and opens
`linkedinagent://oauth?code=...&state=...`. The app then exchanges the code. No server-side
secret is needed on that page.

### 3. Put in your keys

In the app: **Settings**.

- **LinkedIn**: Client ID, Client secret, Redirect URL → **Save** / **Connect**.
  The secret goes to the Android Keystore and is never compiled in.
- **LLM API**: pick a free provider preset, or type any OpenAI-compatible base URL and model
  (default `https://api.openai.com/v1` / `gpt-4o-mini`), then tap **Test connection**.
  - **With an API key**: Groq, Google AI Studio, OpenRouter. Pick one and paste its key.
    The key is stored encrypted and read per request.
  - **No API key needed**: LLM7 (`turbo`), Kilo Gateway (`kilo-auto/free`), OVHcloud
    (`Mistral-Small-3.2-24B-Instruct-2506`). Pick one and leave the key empty. These routes are
    slow and rate limited, and the provider may log prompts, so do not paste secrets. A key is
    optional for higher limits. Model ids change over time; the model field is editable.
  - **Clear key** removes a saved key, for example when you switch from a keyed provider to a
    no-key one.
  - **Save tokens before sending** (on by default) runs a local compressor on the prompt first.
    It removes extra spaces, hidden characters and exact repeated lines or paragraphs. It runs
    on the phone with no network and does not reword the skill instructions or your text.
- **Professional context**: headline, current position, name. The LinkedIn API does not return
  the headline or position, so onboarding asks once. Every prompt includes them.
- **Voice**: build it from three posts in onboarding or in **Settings → Voice**, or edit
  `voice.md` here.
- **Backup and restore**: save the profile context, voice file, LLM URL and model, token
  saver setting and post log to a JSON file, and restore them later. Keys and tokens stay
  out of the file.

No API key is hard-coded anywhere. There is no config file to edit.

### 4. Check these common setup errors

| What you see | What to check |
| --- | --- |
| LinkedIn shows "The redirect_uri does not match the registered value" or a similar error page before sign-in | The **Authorized redirect URL** in LinkedIn and the **Redirect URL** in the app must be identical, character for character: same scheme (`https`), same host, same path, same trailing slash or none. No fragment (`#`). |
| LinkedIn shows "invalid client_id" or "The client_id is not allowed" | The **Client ID** in the app is wrong or has extra spaces. Copy it again from **Auth**. Also confirm the app is in Development mode and your profile is an **App admin**. |
| LinkedIn shows "unauthorized_scope_error" or "Not enough permissions to access" | The product **Sign In with LinkedIn using OpenID Connect** is not added under **Products**, or it is still pending. Wait until it shows as active. |
| After sign-in the browser stays on the redirect page and the app does not open | The hosted page is not `oauth-redirect/index.html` unchanged, or it is not served over HTTPS. Open the redirect URL in a browser and check that it forwards `code` and `state` to `linkedinagent://oauth`. |
| App shows "Sign-in was cancelled" right after the page | You closed the consent screen, or the redirect page was opened without `code` / `state`. Run **Connect LinkedIn** again from the app. |
| App shows "the security state did not match" | The sign-in link was old, or sign-in was started twice. Tap **Connect LinkedIn** again and finish in the same browser. Codes are short-lived and single-use. |
| App shows "LinkedIn rejected the token" or "LinkedIn app credentials are incomplete" | The **Client secret** is wrong (copy the **Primary Client Secret**), or one of the three LinkedIn fields is empty. Enter them in **Settings** and tap **Connect** again. |
| App shows "No app found to open the LinkedIn sign-in page" | No browser is installed on the phone. Install or enable a browser and try again. |
| App shows "Network error" or "The request timed out" | Check the phone's internet connection. LinkedIn sign-in also needs access to `www.linkedin.com` and `api.linkedin.com`. |
| LLM **Test connection** fails with "rejected the key" | The **API key** does not match the provider in the **Base URL**. Copy the key again. |
| LLM **Test connection** fails with a 4xx error or "returned an error" | The **Model** name is not offered by your provider. Use a model your provider lists. |
| LLM **Test connection** fails with "Network error" or "timed out" | Check the **Base URL** (for example `https://api.openai.com/v1`, no trailing slash needed) and the phone's connection. |
| LLM **Test connection** fails with "Rate limited" | Your provider's quota or credit is used up. Check your provider dashboard, then try again. No-key providers also have low limits; wait a minute, pick another preset, or add an optional key for higher limits. |
| LLM **Test connection** fails with "rejected the key" or 401 right after you switched to a no-key provider | An old key from another provider is still saved. Tap **Clear key**, leave the key empty, and test again. |
| "No LLM API key" banner or message appears with a no-key provider | Check the **Base URL** matches a no-key preset exactly (pick the preset again) and tap **Save**. |
| LinkedIn sign-in works but no headline or position appear | This is expected. The official API does not return them. Enter them in **Settings → Professional context**; every workflow uses them. |

### 5. Build and run

Requirements: JDK 17+ (JDK 21 used here), Android SDK platform 37.2 and build-tools 37.0.0.

```bash
# point Gradle at your SDK
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

./gradlew :app:assembleDebug          # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # 76 unit tests
./gradlew :app:assembleRelease        # release APK (needs files/keystore.properties)
./gradlew installDebug                # with a device or emulator connected

./gradlew :desktop:test               # 18 desktop tests (logic, feature, golden prompts, Compose UI)
./gradlew :desktop:desktopDist        # Linux .tar.gz and Windows .zip packages
```

To sign a release build, create `files/keystore.properties` (git ignores `files/`):

```properties
storeFile=files/release.keystore
storePassword=...
keyAlias=linkedinagent
keyPassword=...
```

Without that file, the release build falls back to the debug key.

Or open the folder in Android Studio and press Run.

## Free LLM routes and token saving

Two kinds of free providers are built in as presets:

| Preset | Key | Base URL | Model | Notes |
| --- | --- | --- | --- | --- |
| Groq | Yes | `https://api.groq.com/openai/v1` | `openai/gpt-oss-120b` | Free tier, key from console.groq.com/keys |
| Google AI Studio | Yes | `https://generativelanguage.googleapis.com/v1beta/openai` | `gemini-3.8-flash` | Free tier may use prompts for training outside EEA/UK/Switzerland |
| OpenRouter | Yes | `https://openrouter.ai/api/v1` | `google/gemma-4-31b-it:free` | Free models end in `:free` |
| LLM7 | No | `https://api.llm7.io/v1` | `turbo` | Anonymous limits: 10 requests/min, 500K tokens/day; free token raises them |
| Kilo Gateway | No | `https://api.kilo.ai/api/gateway` | `kilo-auto/free` | 200 requests/hour per IP; upstream may log prompts |
| OVHcloud | No | `https://oai.endpoints.kepler.ai.cloud.ovh.net/v1` | `Mistral-Small-3.2-24B-Instruct-2506` | 2 requests/min per IP; EU-hosted, OVHcloud says data is not stored |

The three no-key presets answered a real chat completion on 2026-12-19 without an API key.
Limits and model names are controlled by the providers and can change. When a no-key preset
answers with a rate limit, the app tries the other two no-key presets in order and notes in
the result footer which provider answered.

Local models (desktop Settings only, no key, no cloud):

| Preset | Base URL | Model | Notes |
| --- | --- | --- | --- |
| Ollama | `http://localhost:11434/v1` | `llama3.2` | Start Ollama first; change the model to one you pulled |
| LM Studio | `http://localhost:1234/v1` | `local-model` | Start the local server in LM Studio first |

Local presets never fall back to a cloud provider and are not rate-limit retried on another host.

`core/TokenSaver.kt` is a local, deterministic prompt compressor. Its rules come from the
"tier 1" steps of the token-saving repos listed in `NOTICE.md`: normalize line endings and
whitespace, remove zero-width space, BOM and soft hyphen (Persian ZWNJ is kept), remove exact
duplicate lines and paragraphs. It never calls a model or the network, and it never drops
content. Turn it off in **Settings → LLM API** if you want the prompt sent exactly as built.

## Security and error handling

- Secrets: AES-256-GCM with a non-exportable Android Keystore key; only ciphertext in prefs.
- OAuth `state` is random per attempt, saved so it survives Android killing the app while the browser is open, and checked on return.
- Token expiry: refresh 5 minutes early, refresh-token grant when LinkedIn provides one,
  re-connect when it does not. Invalid tokens are cleared.
- `429` from the LLM or LinkedIn: shown with the retry delay; LLM and token calls retry twice
  with `Retry-After` (capped at 15 s). Network timeouts and 5xx errors get clear messages.
- `allowBackup="false"`; no token is exported. The carousel PDF is shared through a scoped
  FileProvider.
- Backup export contains only profile context, voice file, LLM base URL and model, token
  saver setting, non-secret LinkedIn app fields and the post log. Keys, the client secret
  and tokens are never written to it.
- Drafts and the post log stay on the phone in app-private storage.
- A LinkedIn token is checked for real when Home or Settings opens: it is refreshed near
  expiry, a rejected token is cleared, and the user sees a reconnect message when needed.
- If the model returns something that is not the requested JSON, the app shows the raw text
  instead of pretending it parsed.
- A large prompt (rough token estimate over 12,000) asks for confirmation before sending.

## Assumptions and limits (please correct me if you want them different)

1. The repo was reachable. It is a pack of eleven Claude skills, not an API client. This app
   therefore reproduces the skills' instructions and data, and adds LinkedIn sign-in.
2. Because the repo says "the skills write, you paste" and forbids automating LinkedIn, the app
   does not request `w_member_social` and does not publish. If you want one-tap publishing, that
   is a deliberate change of behaviour and would need the "Share on LinkedIn" product.
3. Headline and current position are user-entered once, because the official userinfo endpoint
   does not expose them.
4. Inbox, replies, comments and analytics are pasted by you, because no self-serve LinkedIn API
   exposes them.
5. The LinkedIn token exchange needs the client secret, so it runs on the phone with the secret
   you enter. For a public Play Store release, move the exchange to a backend or ask LinkedIn to
   enable its native PKCE flow. Personal use as built here stores it encrypted.
6. Generated text follows the language you write in and the UI language (English or Persian).
   The humanizer's checks are tuned for English, as in the repo; cleaning and scoring still run
   on Persian text, but BURSTINESS, SPECIFICITY and VOICE are English heuristics.
7. The carousel PDF is rendered locally with Android's PdfDocument (text only, no brand images).
   The repo's HTML + headless-Chrome route is not available on a phone.

## Tests

`app/src/test/java/app/linkedinagent/` covers 76 tests:

- humanizer cleaning and scoring (hidden characters, dashes, quotes, swaps, filler, URLs, flags,
  fingerprint cap, verdicts, determinism);
- the bundled repo data (11 skills, 21 hooks, 10 rubric parts / 100 points, word lists);
- prompt building (profile context, voice, log, hook and rubric references, JSON contract);
- result parsing (JSON, fenced JSON, plain-text fallback);
- OAuth URL and callback parsing, state, token expiry and refresh rules;
- retry/backoff rules;
- workflow engine (drafts humanized, analysis untouched, humanizer offline, two-step post,
  voice builder, prompt compaction on and off);
- token saver (spaces, hidden characters, duplicate lines and paragraphs, Persian ZWNJ kept,
  deterministic output, token estimate);
- provider presets (keyed presets need a key, keyless presets work with no key, distinct URLs,
  base URL without a scheme is fixed on save, invalid URLs are rejected, keyless fallback
  order);
- free-provider fallback after a rate limit, streamed text reaching the listener, large-prompt
  token estimates, and restoring a saved result with a rebuilt humanizer report;
- draft serialization and restore (inputs, output, feedback, label, pinned, safe defaults);
- token usage totals (add, ignore zero and negative counts, reset, reload, workflow and provider breakdowns);
- reminder and crash reporting settings persistence;
- backup encryption (round trip, wrong password, plain file detection);
- crash report envelope building from a Sentry DSN (SaaS, self-hosted path, bad DSNs).

Compose smoke tests live in `app/src/androidTest/` and need a device or emulator:
`./gradlew connectedDebugAndroidTest`. They were compiled but not run here.

`desktop/src/test/kotlin/` covers 18 desktop tests: settings, drafts, log, backup round trip
and language files as plain tests; local model presets, plan `.ics` export, carousel PDF,
secret store protection, translation completeness and golden prompt snapshots
(`desktop/src/test/resources/prompt-golden/`, rewrite with `UPDATE_GOLDEN=1`); plus 4 Compose
Desktop UI tests (home, humanizer run, settings language switch, drafts and log screens).
They use an offscreen renderer and need no display. The Linux build needs `libGL`, `libX11`,
`libfontconfig` and at least one font (the CI workflow installs them).

`scripts/check-upstream-skills.sh` compares the bundled skills and data files with the pinned
upstream commit and checks for a newer upstream commit. `.github/workflows/upstream-sync.yml`
runs it every Monday. When it reports a new commit, review the diff, copy changed files, and
update the pinned commit in the script and in the README.

For the steps that need a real phone, a real LinkedIn app and a real LLM key, see
[docs/real-device-test.md](docs/real-device-test.md). For store readiness, see
[docs/play-store-listing.md](docs/play-store-listing.md) and
[docs/privacy-policy.md](docs/privacy-policy.md). The checksum check is
`scripts/check-readme-checksum.sh`.

## License and attribution

The app code is licensed under the [MIT License](LICENSE).
The bundled skill files are pinned at commit `f919996da17c6243432e77fb22ade7cd1efa93d9`;
`scripts/check-upstream-skills.sh` checks for changes.

The skill instructions and data in `app/src/main/resources/` come from
[pedrambuilds/linkedin-agent-skill](https://github.com/pedrambuilds/linkedin-agent-skill),
also MIT licensed; see `app/src/main/resources/LICENSE-linkedin-agent-skill.txt`. Not
affiliated with LinkedIn.
