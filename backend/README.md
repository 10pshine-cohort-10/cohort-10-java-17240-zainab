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
| `APP_LOG_LEVEL` | `INFO` |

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

Endpoints: `POST /api/auth/signup`, `POST /api/auth/login`, and `GET /api/users/me` with an `Authorization: Bearer <token>` header.

Signup accepts either an `email` or a `phone` value, but not both. Login accepts either one in the `identifier` field:

```json
{
  "identifier": "jane@example.com",
  "password": "password123"
}
```

For existing clients, login also accepts `email` or `phone` as aliases for `identifier`.

### Contacts

All contact endpoints require an `Authorization: Bearer <token>` header. Contacts are scoped to the authenticated user.

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/api/contacts` | Create a contact |
| `GET` | `/api/contacts` | List contacts with pagination and filters |
| `GET` | `/api/contacts/{id}` | Get a contact profile |
| `PUT` | `/api/contacts/{id}` | Update a contact |
| `DELETE` | `/api/contacts/{id}` | Delete a contact |

List query parameters:

- `page` — default `0`
- `size` — default `20`, maximum `100`
- `search` — matches first or last name
- `firstName`
- `lastName`
- `sortBy` — `firstName`, `lastName`, `title`, `createdAt`, or `updatedAt`
- `sortDir` — `asc` or `desc`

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
  ]
}
```

Phone numbers are normalized before saving. `DELETE /api/contacts/{id}` returns `204 No Content`.

