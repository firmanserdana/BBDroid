# Runbook: Outlook / Hotmail / Microsoft 365 mail in the Hub

Microsoft no longer accepts passwords from other apps for Outlook.com and Microsoft 365 mail. BBDroid signs in with
OAuth 2.0 (authorization code + PKCE, no client secret) and then uses IMAP and SMTP with that token (XOAUTH2).
Like the Gmail API, this needs an app registration that **you** own. Without it, Settings shows "Microsoft sign-in
isn't set up in this build yet".

Nothing here touches the phone's firmware; it's all web console + a Gradle property.

## Sources (read 2026-11-06)
- Register an app: https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-register-app
- Add a redirect URI: https://learn.microsoft.com/en-us/entra/identity-platform/how-to-add-redirect-uri
- IMAP/SMTP with OAuth (scopes, XOAUTH2): https://learn.microsoft.com/en-us/exchange/client-developer/legacy-protocols/how-to-authenticate-an-imap-pop-smtp-application-by-using-oauth
- Outlook.com server settings: https://support.microsoft.com/en-us/office/pop-imap-and-smtp-settings-for-outlook-com-d088b986-291d-42b8-9564-9c414e2aa040

## 1. Decide the app id first
The redirect URI contains the Android application id (`<applicationId>://oauth/microsoft`). It is still the placeholder
`dev.example.bbdroid`; see "App id" in `docs/DECISIONS.md`. Register with the final id, or add a second redirect URI
when the id changes.

## 2. Register the app (Microsoft Entra admin center)
1. Sign in at https://entra.microsoft.com (a free personal Azure account works).
2. **Entra ID** > **App registrations** > **New registration**.
3. Name: `BBDroid` (users see it on the consent screen).
4. **Supported account types**: **Any Entra ID Tenant + Personal Microsoft accounts** (covers Outlook.com/Hotmail and
   work/school accounts). Pick **Personal accounts only** if you only need Outlook.com.
5. **Register**. Copy the **Application (client) ID** from the **Overview** page.

## 3. Redirect URI
1. In the app: **Manage** > **Authentication** > **Add Redirect URI**.
2. Tile: **Mobile and desktop applications** (BBDroid doesn't use MSAL or a broker).
3. **Custom redirect URIs**: `dev.example.bbdroid://oauth/microsoft` (replace with the real app id later). **Configure**.

## 4. API permissions
**Manage** > **API permissions** > **Add a permission** > **APIs my organization uses** (or Microsoft Graph for the
OpenID ones) and add the delegated permissions BBDroid asks for:
`offline_access`, `openid`, `email`, `IMAP.AccessAsUser.All`, `SMTP.Send` (the last two are on Office 365 Exchange
Online, shown as `https://outlook.office.com/...` scopes). For personal accounts the user consents on first sign-in;
for a work tenant an admin may have to grant consent.

## 5. Build with the client id
The id is not secret, but keep it out of the repo so forks don't reuse your registration. Put it in your user Gradle
properties (not the project's):

```
echo "bbdroid.msClientId=<Application (client) ID>" >> ~/.gradle/gradle.properties
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew assembleDebug
```

## 6. Use it
Settings > Mail accounts > **Sign in with Microsoft (Outlook, Hotmail, Microsoft 365)…** opens the browser, you sign in
and approve, and the browser hands back to BBDroid, which adds the account and syncs.

Outlook.com accounts: IMAP must be on (Outlook.com settings > Mail > Forwarding and IMAP), per Microsoft's settings page.

## Notes
- The refresh token is stored encrypted (Android Keystore, excluded from backups) like IMAP passwords; access tokens
  stay in memory. Removing the account deletes it.
- Work/school tenants can block IMAP/SMTP AUTH; the error then comes from the server and shows on the account.
- Not verified yet: no app registration exists for this project, so the sign-in has not been run end to end.
