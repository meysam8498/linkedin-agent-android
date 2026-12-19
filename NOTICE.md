# Notice

This app reproduces the workflow of
[pedrambuilds/linkedin-agent-skill](https://github.com/pedrambuilds/linkedin-agent-skill),
which is MIT licensed.

The following files are copies from that repository, bundled as app resources:

- `app/src/main/resources/skills/li-*/SKILL.md`
- `app/src/main/resources/skills/li-post/voice-template.md`
- `app/src/main/resources/repo/hooks.json`
- `app/src/main/resources/repo/rubric.json`
- `app/src/main/resources/repo/words.json`
- `app/src/main/resources/LICENSE-linkedin-agent-skill.txt`

`app/src/main/java/app/linkedinagent/core/Humanizer.kt` is a Kotlin port of the repository's
`skills/li-human/humanizer.py` (MIT).

The repository author is Pedram (@pedrambuilds). This app is not affiliated with LinkedIn.
"LinkedIn" is a trademark of LinkedIn Corporation.

`app/src/main/java/app/linkedinagent/core/TokenSaver.kt` adapts the deterministic prompt
compaction ideas (normalize structure, drop invisible characters, remove exact repeats) of
these open-source projects. No code was copied.

- [Taha-azizi/contextpress](https://github.com/Taha-azizi/contextpress)
- [shaminchokshi/less-tokens](https://github.com/shaminchokshi/less-tokens)
- [ingridtoulotte/context-compressor](https://github.com/ingridtoulotte/context-compressor)
- [headroomlabs-ai/headroom](https://github.com/headroomlabs-ai/headroom)

The keyless provider list (LLM7, Kilo Gateway, OVHcloud) was checked with these community
lists of free AI APIs and with each provider's live API on 2026-12-19:

- [IdoY12/awesome-free-ai-apis](https://github.com/IdoY12/awesome-free-ai-apis)
- [KhairallahA/awesome-free-ai](https://github.com/KhairallahA/awesome-free-ai)

This app is not affiliated with any of the LLM providers listed in Settings.
