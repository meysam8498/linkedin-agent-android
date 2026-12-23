# Real-device test

Use this checklist on a real Android phone with the LinkedIn app installed and a real LLM key.
The wasmdroid test covered onboarding, Settings and the free no-key LLM7 connection test only.
A real LinkedIn sign-in and a real workflow need a phone with your own accounts.

## Before you start

- Install the release APK from the GitHub release page (`linkedin-agent-release.apk`).
- For the LinkedIn sign-in: a LinkedIn developer app with the product
  **Sign In with LinkedIn using OpenID Connect**, your profile as an app admin, the
  **Client ID**, the **Primary Client Secret**, and an HTTPS **Authorized redirect URL** that
  hosts `oauth-redirect/index.html` unchanged.
- For the LLM: one API key (for example Groq) or one of the free no-key presets.
- Have one real post, one real comment thread and three posts you wrote ready to paste.

## 1. Launch and onboarding

1. Open the app from the launcher.
2. Check that the onboarding screen opens and the phone language is not changed.
3. Pick English, then Persian, then back to English. The layout must flip for Persian.
4. Enter a name, headline and current position. Tap **Save and continue**.
5. Expected: Home opens, and the profile context card shows your headline and position.

## 2. LLM connection

1. Open **Settings → LLM API**.
2. Pick the Groq preset, paste your key, tap **Test connection**.
3. Expected: **Connection works.**
4. Pick a no-key preset (LLM7) with an empty key and tap **Test connection** again.
5. Expected: either **Connection works.** or a clear rate-limit message. Tap **Clear key** if
   the test says the provider rejected the key.

## 3. LinkedIn sign-in

1. In **Settings → LinkedIn app**, enter the Client ID, Client secret and Redirect URL.
2. Tap **Connect LinkedIn**. The browser opens the LinkedIn consent page.
3. Sign in and approve. Expected: the browser returns to the app through
   `linkedinagent://oauth`.
4. Expected: Settings shows **Connected as (your name)**, the token expiry time, and whether a
   refresh token is stored. Home shows your name and expiry time.
5. Tap **Disconnect**, then connect again. Expected: a second sign-in also works.
6. Put the phone in airplane mode and open Home. With a still-valid token, Home must still
   show you as connected. With an expired token, Home must show a reconnect or refresh message
   and the **Connect LinkedIn** button.

## 4. Post workflow (hooks, post, humanizer, log)

1. Open **Post**. Paste one real event, number or opinion. Tap **Run**.
2. Expected: live raw text appears while the model writes, then three hooks appear. Pick one.
3. Expected: the finished post appears, cleaned by the humanizer, with its character count and
   score panel. Tactics to check: no em dashes, no curly quotes, no stock AI words.
4. Tap **Copy**, then open the LinkedIn app and paste it into a new post. Do not publish yet.
5. Return to the app and tap **Mark as posted**.
6. Open **Post log** from Home. Expected: one entry with today's date, `POST`, the hook label
   and the first line. Tap **Edit**, change the first line, save. Tap **Export as Markdown**
   and open the saved file.

## 5. Drafts survive a process kill

1. Open **Comment**, paste a post, tap **Run**, and wait for the result.
2. Press Home, open Android Settings → Apps → LinkedIn Agent → **Force stop**.
3. Open the app again, open **Comment**.
4. Expected: the pasted text and the last result come back, with the humanizer scores.

## 6. Share target

1. Open the LinkedIn app, open a post, tap **Share** → **Copy** or use the system share sheet
   where available and pick **LinkedIn Agent**.
2. Expected: the app opens **Share to LinkedIn Agent** with the text preview.
3. Pick **Comment**. Expected: the Comment screen opens with the shared text in the first field.
4. Tap **Run**. Expected: two comments.

## 7. Free-provider fallback

1. In Settings, pick LLM7 with no key and save.
2. Run a short **Humanizer** check on a pasted post (local, no network). Expected: it works in
   airplane mode.
3. With network on, run **Comment** on a short post. If LLM7 answers "rate limited", expected:
   the result still arrives from Kilo Gateway or OVHcloud, and the footer says which provider
   was used after the rate limit.

## 8. Large-prompt warning

1. Open **Comment** and paste about 50,000 characters of text.
2. Tap **Run**. Expected: a **Large prompt** dialog with a token estimate.
3. Tap **Cancel**. Expected: nothing is sent. Tap **Run** again, then **Send anyway**. Expected:
   the request is sent.

## 9. Backup and restore

1. In **Settings → Backup and restore**, tap **Export backup** and save the JSON file.
2. Change your headline. Tap **Import backup** and pick the saved file.
3. Expected: the old headline, voice file and post log come back. API keys and LinkedIn tokens
   stay as they were. The JSON file must not contain `api_key`, `client_secret` or tokens.

## 10. Weekly plan calendar

1. Open **Weekly plan**, fill in the fields and tap **Run**.
2. In the result, tap **Add to calendar**. Expected: the Android share sheet opens with an
   `.ics` file. Open it in your calendar app and check that the day and time entries match the
   plan lines.
3. Check that the plan text has no day lines: the button reports a clear error and shares
   nothing.

## 11. Release signing and update

1. Install `linkedin-agent-release.apk` over an older install from this repo.
2. Expected: Android installs it as an update without uninstalling the old app, because both
   builds use the same release signing key.
3. Run the app once, then rotate the phone on Home and in a workflow result. Expected: the
   screen stays and text fields keep their values.

## Known limits on this checklist

- The unit tests and wasmdroid run cannot check real LinkedIn OAuth, real LinkedIn app
  sharing, or real provider rate limiting. Those steps need your phone and accounts.
- If step 3 shows "redirect_uri does not match", the registered redirect URL and the app field
  differ. Compare them character for character.
