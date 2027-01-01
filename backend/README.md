```markdown
## Backend

Spring Boot API on Java 17. It runs on `http://localhost:8080` and connects to SQL Server. Tests use an in-memory H2 database, so they do not need a running SQL Server.

Backend development requires JDK 17 installed with `JAVA_HOME` set to it. A JRE alone is not enough to compile the application and tests.

Set these environment variables before running the app:

| Variable | Default |
| --- | --- |
| `DB_URL` | `jdbc:sqlserver://localhost:1433;databaseName=contact_management;encrypt=true;trustServerCertificate=true` |
| `DB_USERNAME` | `sa` |
| `DB_PASSWORD` | empty |
| `JPA_DDL_AUTO` | `update` |
| `JWT_SECRET` | required; use at least 32 characters |
| `JWT_EXPIRATION_MINUTES` | `60` |
| `MAIL_HOST` | `smtp.gmail.com` |
| `MAIL_PORT` | `587` |
| `MAIL_USERNAME` | required for email signup and resend; Gmail address sending verification emails |
| `MAIL_PASSWORD` | required with `MAIL_USERNAME`; Gmail app password |
| `FRONTEND_URL` | `http://localhost:5173` |
| `APP_LOG_LEVEL` | `INFO` |

Email signup and resend require mail to be configured. If mail is not configured or sending fails, the request fails and no new account or replacement verification token is committed.

Create the `contact_management` database in SQL Server first, or override `DB_URL` to point at an existing database. Hibernate creates or updates the tables based on `JPA_DDL_AUTO`.

Run these commands from this `backend/` directory:

```bash
# Windows (PowerShell)
.\gradlew.bat bootRun
.\gradlew.bat test

# macOS/Linux
sh ./gradlew bootRun
sh ./gradlew test

```

Endpoints: `POST /api/auth/signup`, `POST /api/auth/login`, `POST /api/auth/verify-email`, `POST /api/auth/resend-verification`, `POST /api/auth/logout`, `GET /api/users/me`, and `PUT /api/users/me/password` with an `Authorization: Bearer <token>` header.

Signup requires either an `email` or a `phone` number (not both). Email accounts must verify their email address before logging in; phone accounts are verified immediately. Login accepts an email address or phone number in the `identifier` field:

```json
{
  "identifier": "jane@example.com",
  "password": "password123"
}

```

For existing clients, login also accepts `email` or `phone` as aliases for `identifier`.

Email signup sends a verification link to `FRONTEND_URL/verify-email?token=...`. Submit the token to `POST /api/auth/verify-email` (`{ "token": "..." }`). Unverified email accounts receive `403 Forbidden` on login until verified. `POST /api/auth/resend-verification` accepts `{ "email": "..." }`; a failed resend leaves the previous verification link valid.

`POST /api/auth/logout` requires a bearer token and invalidates all existing tokens for that user. Tokens are otherwise valid until expiry.

### Change password

`PUT /api/users/me/password` changes the authenticated user's password:

```json
{
  "currentPassword": "password123",
  "newPassword": "newPassword123"
}
```

The current password must match, and the new password must be at least 8 characters, at most 72 UTF-8 bytes, and different from the current password. If another request changes the password before this request reads the user, old-password validation fails and returns `400 Bad Request`. If the change happens between the read and the conditional update, the stale request returns `409 Conflict`. Already issued tokens remain valid until they expire.

### Contacts

All contact endpoints require an `Authorization: Bearer <token>` header. Contacts are scoped to the authenticated user.

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/api/contacts` | Create a contact |
| `GET` | `/api/contacts` | List contacts with pagination and filters |
| `GET` | `/api/contacts/{id}` | Get a contact profile |
| `PUT` | `/api/contacts/{id}` | Update a contact |
| `DELETE` | `/api/contacts/{id}` | Delete a contact |
| `GET` | `/api/contacts/export` | Export the authenticated user's contacts as CSV |
| `POST` | `/api/contacts/import` | Import contacts from a CSV upload |

List query parameters:

* `page` — default `0`
* `size` — default `20`, maximum `100`
* `search` — matches first or last name
* `firstName`
* `lastName`
* `sortBy` — `firstName`, `lastName`, `title`, `createdAt`, or `updatedAt`
* `sortDir` — `asc` or `desc`

Example create/update request:

```json
{
  "firstName": "Jane",
  "lastName": "Doe",
  "title": "Engineering Manager",
  "emails": [
    {
      "label": "work",
      "email": "jane.doe@example.com"
    }
  ],
  "phones": [
    {
      "label": "mobile",
      "phone": "+1 (555) 123-4567"
    }
  ],
  "version": 0
}

```

`version` is ignored on create and required on update. Send the `version` returned by the latest contact response; a stale version returns `409 Conflict` and leaves the contact unchanged.

Phone numbers are normalized before saving. `DELETE /api/contacts/{id}` returns `204 No Content`.

Name filters match literal text: `%`, `_`, `\`, and `[` are treated as ordinary characters rather than wildcards.

### Contact CSV export and import

`GET /api/contacts/export` downloads the authenticated user's contacts as `contacts.csv` (`text/csv`), sorted by last name, first name, then ID.

`POST /api/contacts/import` accepts a `multipart/form-data` request with a `file` part and returns `201 Created`:

```json
{
  "success": true,
  "message": "Contacts imported",
  "data": {
    "imported": 2
  }
}
```

Import is atomic: if any row is invalid, no contacts are saved. A file can contain at most 1,000 contact rows, and all required/optional columns follow the same validation rules as contact create/update.

CSV columns are `firstName,lastName,title,emails,phones`. The `emails` and `phones` cells contain JSON arrays matching the API fields:

```csv
firstName,lastName,title,emails,phones
Jane,Doe,Engineering Manager,"[{""label"":""work"",""email"":""jane.doe@example.com""}]","[{""label"":""mobile"",""phone"":""+15551234567""}]"
```

`title`, `emails`, and `phones` may be left empty. Exported files use this format. Direct re-import is limited to 1,000 contacts; if an export contains more than 1,000 contacts, split it into files of at most 1,000 contact rows before importing.

First name, last name, and title values that start with `=`, `+`, `-`, `@`, a tab, a carriage return, or `'` are prefixed with `'` on export to prevent spreadsheet formula execution; `emails` and `phones` are unchanged. Import removes one leading `'` when it is followed by one of those characters or another `'`, so `=literal`, `'=literal`, and `''=literal` round-trip cleanly. Imported files must be valid UTF-8, and malformed CSV or invalid rows return `400 Bad Request` without saving any contacts.

### SonarQube

The backend uses the SonarQube Gradle plugin with JaCoCo for test coverage. The plugin is pinned to version 7.5 so the scanner supports Java 17.

Start a local SonarQube Community Build at `http://localhost:9000`, or point `SONAR_HOST_URL` at another server. Create a project with the key `contact-management-backend` (or override it with `SONAR_PROJECT_KEY`) and generate a user token. The token and server-side rules/quality gate are managed in SonarQube, not in this repository.

Set the token in an environment variable. Never commit it.

```powershell
$env:SONAR_HOST_URL = "http://localhost:9000"
$env:SONAR_TOKEN = "<your-token>"
.\gradlew.bat sonar
```

`SONAR_HOST_URL` defaults to `http://localhost:9000`. Non-loopback hosts must use `https://`; to intentionally allow a non-HTTPS remote URL, set `SONAR_ALLOW_INSECURE_HTTP=true` or pass `-Psonar.allowInsecureHttp=true`. The `sonar` task runs the tests, generates the JaCoCo XML and HTML reports under `build/reports/jacoco/test/`, and sends the analysis to SonarQube. Open the SonarQube dashboard to review issues and the quality gate.

For SonarQube Cloud, also set the organization and a unique project key:

```powershell
$env:SONAR_HOST_URL = "https://sonarcloud.io"
$env:SONAR_ORGANIZATION = "<organization-key>"
$env:SONAR_PROJECT_KEY = "<unique-project-key>"
$env:SONAR_TOKEN = "<your-token>"
.\gradlew.bat sonar
```

### Rollback and compatibility

This backend stores contacts and supports email or phone accounts. Phone login normalizes separators when matching legacy rows.

If you roll back to a build that predates these features, keep the existing database (rows and signing key) and expect the older build to:

* reject phone-only sign-in because it requires an email;
* reject the `identifier` login field; clients that switched from `email` to `identifier` must send `email` again or be routed to a compatible backend (clients that kept using `email` work with both versions);
* reject logout and email-verification endpoints;
* have no contact endpoints, so stored contacts cannot be read or written.

A binary rollback alone does not immediately revoke sessions, as already-issued tokens may keep working until they expire. Retain a phone-capable login path and a contact-capable backend—or restore a compatible version against the preserved database—and do not discard the `app_users`, `contacts`, `contact_emails`, or `contact_phones` tables during a rollback.

```

```