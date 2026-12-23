# Privacy policy for LinkedIn Agent (Android)

Last update: 2026-12-23

LinkedIn Agent is a writing helper. It does not post, comment, message or automate LinkedIn.
The app is not affiliated with LinkedIn.

## Data the app keeps on your phone

- Your profile context (name, headline, current position), voice file and app settings.
- Your post log and saved drafts.
- A local crash log. It stays on the phone unless you share it.
- LinkedIn app credentials and tokens, and LLM API keys, stored encrypted with the Android
  Keystore. The app never puts them in backup files.

## Desktop app

The desktop app (Windows and Linux) keeps the same data in `~/.linkedin-agent/desktop`. Secrets
(LLM key, LinkedIn secret, tokens) use Windows DPAPI for the current user, Linux libsecret
(`secret-tool`), or macOS Keychain (`security`) when available. If no keychain tool is found,
they stay in a local JSON file with owner-only permissions. A local model preset (Ollama or
LM Studio) sends prompts only to `localhost`; nothing goes to a cloud provider.

## When data leaves the phone

- **LinkedIn sign-in**: the app sends the authorization code, client secret and token requests
  to LinkedIn only when you tap Connect LinkedIn. It asks for `openid profile email` only.
- **LLM providers**: when you run an AI workflow or Test connection, the prompt and your
  profile context are sent to the provider you picked. The provider's own privacy policy
  applies. No-key providers may log prompts; the app says so in Settings.
- **Hosted crash reports (opt-in)**: off by default. If you turn it on and enter a
  Sentry-compatible DSN, a crash report is sent to that endpoint. You control the endpoint.
- **Update check**: the app reads the public GitHub release feed to find a newer version.

The app has no analytics, ads or tracking. It does not sell data.

## Your choices

- Clear a saved key or LinkedIn session in Settings.
- Export or import backups. Backup files do not contain keys, client secret or tokens.
- Use optional password encryption for backup files.
- Export a carousel PDF or weekly plan `.ics` file. Both stay local until you share them.
- Pick a local model (desktop) so prompts never leave your computer.
- Desktop: clear a key in Settings; the OS keychain or DPAPI entry is removed.
- Turn off token saving, crash reports or the weekly reminder in Settings.
- Delete app data from Android settings to remove all local files.

## Contact

Open an issue at https://github.com/meysam8498/linkedin-agent-android/issues.
