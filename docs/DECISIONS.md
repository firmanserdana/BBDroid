# Decisions waiting for the user

## App id (Android applicationId)
Currently the placeholder `dev.example.bbdroid` (CLAUDE.md: ask before publishing). It becomes permanent once the app is
published or OAuth clients are registered: Google (Gmail API) and Microsoft (Outlook) both tie their app registration
to it, and Android treats a different id as a different app (settings, accounts and Hub history don't carry over).

**Recommendation: `io.github.firmanserdana.bbdroid`**

- The reverse-domain id should be a domain you control. You don't need to buy one: GitHub gives every user
  `<username>.github.io`, and the project already lives at github.com/firmanserdana/BBDroid, so
  `io.github.firmanserdana` is yours and stays yours. (Same convention F-Droid and many open-source apps use.)
- All lower case, no dashes or underscores (GitHub usernames may contain dashes; this one doesn't), ends in the
  app name. Valid per Android's rules (segments start with a letter; letters, digits and underscores only).
- Neutral: no "blackberry"/"bb10" trademark wording beyond the existing project name.

Alternatives: `dev.firmanserdana.bbdroid` if you own `firmanserdana.dev`; or a personal domain you own, reversed.

**What changes when you pick it** (one commit, done by Claude on request):
`applicationId` in `app/build.gradle.kts` (the Kotlin `namespace` can stay), the intent action strings in
`HomeActivity`/`MailNotifier`, and the redirect URIs in the two OAuth runbooks. Because the id changes, the emulator/
phone install counts as a new app: grant Notification Access again and re-add mail accounts.

## Still open (unchanged)
- Gmail API OAuth client: `docs/runbooks/gmail-api-setup.md` (later, per user 2026-11-06).
- Microsoft app registration: `docs/runbooks/microsoft-mail-setup.md`.
- Testing on the Note10 (later), unit tests (later).
