# LUMO Studio project continuity

These instructions apply to work on this project in this repository. The owner wants an enduring record of every LUMO Studio project session in [salbatro-p/Lumo-Studio](https://github.com/salbatro-p/Lumo-Studio). Use concise Arabic for project handoffs and respond to the owner in Moroccan Darija unless asked otherwise.

## At session start

1. Inspect current GitHub main, the working tree, [STATUS.md](STATUS.md), the latest [session](docs/sessions), and the relevant [roadmap items](docs/ROADMAP.md). Reconcile concurrent changes. Preserve local edits and existing history.
2. Consult [the development method](CONTRIBUTING.md), [architecture](docs/ARCHITECTURE.md) and the matching phase issue. Use the stable LM number in changes, tests and handoffs. A new project decision without an implementation also merits a short note.
3. The canonical app lives in Lumo2. Keep a single working source. Never commit SDKs, build output, signing material, tokens, private voice submissions or transcripts of conversations. Preserve Snow attribution and the private-use restrictions on the bundled lesson.

## While working

- Reproduce a defect before marking it fixed. Check both models for relevant changes. Separate tests on a real device, emulator checks, JVM assertions and replay of saved predictions.
- Maintain silence handling, repeat playback, user corrections, project recovery, full-body framing, and preview-only backgrounds. Changes to the project format need migration and recovery tests.
- Keep explicit user review for assistant actions. Do not add permissions or remote uploads implicitly. Do not distribute builds publicly.
- Follow the owner's task boundaries. A planning or review session need not change the APK.

## Before the final response for every project session

1. Update the JSON plan only when facts change. Regenerate the Markdown view with `python3 scripts/roadmap.py --write`. Attach concrete evidence before marking a task done. Keep the corresponding GitHub issue checklist in sync, preserving other edits. Update release notes for user-visible changes and record major decisions.
2. Append a new Arabic project summary with `python3 scripts/session.py add` as described in [CONTRIBUTING.md](CONTRIBUTING.md). This also refreshes STATUS.md. Include scope, changes, decisions, tests actually run, limitations and the next actionable step. Use a new file even for a second session on the same day. Preserve previous notes. Do not log unrelated conversations or private personal details.
3. Run the checks appropriate to the change. At minimum run `python3 scripts/check_repo.py` and inspect the staged diff. For app changes run the JVM suite, build and verify the APK, then run relevant UI and export checks where available. Never imply a hardware test ran without evidence.
4. Commit and push the session record and authorized project changes to main when permitted. Use a short-lived branch and PR if protection or review requires one. Never force-push. Fetch or read back GitHub to verify the commit and the latest note. Report a link, any limitations and what remains. If access fails, retain the work locally and explain the precise blocker. Do not claim an upload without verification.

These rules guide sessions that have access to this repository. The app does not read external chats. Repository checks cannot observe chats or create missing project notes automatically.
