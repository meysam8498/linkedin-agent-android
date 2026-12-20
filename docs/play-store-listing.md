# Play Store readiness

This file lists the store text and checks needed before a public Play Store release.

## Listing text

- **Name**: LinkedIn Agent
- **Short description (80 chars)**: Write LinkedIn posts, comments and plans with your own voice.
- **Full description**: LinkedIn Agent runs eleven writing workflows from the
  linkedin-agent-skill project on your phone. It writes posts, comments, replies, outreach,
  carousels, profile rewrites and a weekly plan. It never posts for you. You review the draft,
  copy it and paste it into LinkedIn yourself. The humanizer runs on the phone with no network.

## Data safety form draft

| Question | Answer |
| --- | --- |
| Does the app collect or share data? | No automatic collection. The user can opt in to hosted crash reports. |
| Data types | App activity: crash logs (optional). Personal info: profile name, headline and position stay on the phone and are sent to the chosen LLM when the user runs a workflow. |
| Is data encrypted in transit? | Yes, HTTPS only. |
| Can users delete data? | Yes, in the app or by clearing app data. |
| Is data shared with third parties? | Prompts go to the LLM provider the user picks. Crash logs go to the user's chosen endpoint only when enabled. |

## Before publishing

1. Host `docs/privacy-policy.md` at a public HTTPS URL and put that URL in Play Console.
2. Make screenshots on a phone: Home, Workflow result, Humanizer score, Settings, Drafts.
   Use the steps in `docs/real-device-test.md`.
3. Create the app signing key in Play Console or upload an upload key. Never commit keys.
4. Complete the content rating form: no ads, no user-generated content sharing, no purchases.
5. Fill the Data safety form with the table above.
6. Run `scripts/check-readme-checksum.sh` on the final APK and update README.
