# Decisions waiting for the user

## App id (Android applicationId) — Applied
Set to **`io.github.firmanserdana.bbdroid`** (Kotlin `namespace` stays `dev.example.bbdroid`). Intent action/extra strings use `BuildConfig.APPLICATION_ID`, and the OAuth runbooks use `io.github.firmanserdana.bbdroid`.

- The reverse-domain id matches `github.com/firmanserdana/BBDroid` (`io.github.firmanserdana`).
- Installing with the new id counts as a new app: grant Notification Access again and re-add mail accounts.

## Still open (unchanged)
- Gmail API OAuth client: `docs/runbooks/gmail-api-setup.md` (later, per user 2026-11-06).
- Microsoft app registration: `docs/runbooks/microsoft-mail-setup.md`.
- Testing on the Note10 (later), unit tests (later).
