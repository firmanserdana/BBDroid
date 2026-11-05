# Runbook: enable "Sign in with Google (Gmail)" in BBDroid

BBDroid's Gmail account option uses Google Identity Services `AuthorizationClient` with the Gmail API scope
`https://www.googleapis.com/auth/gmail.modify` (read, mark read/unread, archive, trash, send; no permanent delete).
Google only grants that to an app it knows: you need an **Android OAuth client** in a Google Cloud project you own,
matching BBDroid's **package name** and **signing certificate SHA-1**. Until that exists, the button fails with
"Gmail sign-in isn't set up for this build yet".

IMAP accounts (Settings > Mail accounts > Add email account) need none of this. For Gmail over IMAP, use an app password.

Sources (read 2026-11-05):
- Android authorization setup: https://developer.android.com/identity/authorization ("Set up your Google Cloud Console project")
- Testing-status token lifetime: https://developers.google.com/identity/protocols/oauth2 ("Refresh token expiration")

## Before you start
- **Package name.** BBDroid still uses the placeholder `dev.example.bbdroid`. The OAuth client is tied to the package name,
  so choose the real one first (CLAUDE.md: ask before publishing). Changing it later means making a new OAuth client.
- **Signing certificate.** Debug builds are signed with the local debug key (`~/.android/debug.keystore`). A release key gives
  a different SHA-1, and each one needs its own Android client.

## Steps (you do these in your browser)
1. Open https://console.cloud.google.com/ and create a project (e.g. "BBDroid").
2. APIs & Services > Library > search **Gmail API** > Enable.
3. Google Auth Platform > **Branding**: app name "BBDroid", your support email, and a developer contact email.
   Don't use BlackBerry names or logos.
4. **Audience**: User type **External**, publishing status **Testing**. Under **Test users**, add the Google account(s)
   you'll sign in with. Only test users can sign in while the app is in Testing.
5. **Data access**: add the scope `https://www.googleapis.com/auth/gmail.modify`. Google lists it as restricted.
   That's fine for test users. Publishing to the public would need Google's verification and a security assessment.
6. **Clients** > Create client > type **Android**:
   - Package name: the real package name (or `dev.example.bbdroid` for a private debug test).
   - SHA-1: print it with
     ```
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
     ```
     (for a release key, use your own keystore and alias).
   Google's guide also has you create a "Web application" client. BBDroid doesn't use a server (no `requestOfflineAccess`),
   so you can skip that one.
7. Wait a few minutes, then on the phone: BBDroid > Edit Frames > Settings > Mail accounts > **Sign in with Google (Gmail)**.
   Choose the test account and allow access. The account shows up with its last sync time, and its inbox appears in the Hub.

## Notes
- While the project is in **Testing**, Google limits the grant's lifetime (refresh tokens for Testing apps expire after 7 days).
  When that happens, the account shows "Google needs you to sign in again". Tap Sign in with Google again.
- Removing the account in BBDroid deletes its mail from the Hub. To revoke access on Google's side, use
  https://myaccount.google.com/connections.
- Nothing here touches the phone's partitions. This runbook is safe to follow on any device.
