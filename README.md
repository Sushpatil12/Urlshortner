# URL Shortener

[![CI](https://github.com/Sushpatil12/Urlshortner/actions/workflows/ci.yml/badge.svg)](https://github.com/Sushpatil12/Urlshortner/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-17-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4-brightgreen) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue) ![Docker](https://img.shields.io/badge/Docker-ready-blue)

A backend URL shortening service built with Java 17, Spring Boot and PostgreSQL. It turns long URLs into short, unguessable codes and redirects visitors to the original link, with optional custom aliases and expiry.

## Features

- Random 7-character Base62 short codes, or your own alias (4-20 characters)
- Optional expiry time
- Redirects with correct status codes: `302` found, `404` unknown, `410` expired
- Atomic click counting
- Request validation and consistent JSON errors (Spring `ProblemDetail`)
- Swagger UI for trying the API

## Run it

**With Docker** (no Java or PostgreSQL needed):

```bash
docker compose up --build
```

**Locally:** needs Java 17+ and PostgreSQL. Create a database, set `DB_URL`, `DB_USERNAME` and `DB_PASSWORD`, then run `./mvnw spring-boot:run`.

Either way, open **http://localhost:8080/swagger-ui.html**. The table is created automatically on first start.

## API

**Create a link:** `POST /api/v1/urls`

```json
{ "url": "https://example.com/long/path", "alias": "mylink", "expiresAt": "2027-01-01T00:00:00Z" }
```

`alias` and `expiresAt` are optional. Returns `201` with `shortCode`, `shortUrl` and `originalUrl`.

**Open a link:** `GET /{code}` returns `302` with a `Location` header.

| Status | Meaning |
|---|---|
| 400 | Invalid URL, alias or expiry, or broken JSON |
| 404 | Unknown short code |
| 409 | Alias already taken or reserved |
| 410 | Link has expired |

## Database

One table, `urls`:

| Column | Type | Notes |
|---|---|---|
| `id` | `BIGINT` | Primary key, auto-generated |
| `short_code` | `VARCHAR(20)` | Not null, **unique** |
| `original_url` | `TEXT` | Not null |
| `created_at` | `TIMESTAMPTZ` | Set automatically |
| `expires_at` | `TIMESTAMPTZ` | Nullable |
| `click_count` | `BIGINT` | Starts at 0 |

The unique index on `short_code` guarantees no duplicates, even under concurrent requests, and keeps redirect lookups fast.

## Design decisions

- **Random codes, not sequential IDs:** sequential IDs are guessable and reveal how many links exist.
- **The database decides uniqueness:** the service inserts and relies on the unique constraint (a duplicate alias gives `409`, a rare code collision is retried) instead of a check-then-insert that two requests could both pass.
- **No transaction around the retry loop:** a failed insert aborts a PostgreSQL transaction, so each attempt runs in its own.
- **`302`, not `301`:** every click passes through the service, so it can be counted.
- **Atomic click counter:** updated in SQL (`click_count + 1`), so simultaneous clicks are never lost.
- **Safe input:** only `http`/`https` URLs, max 2048 characters, own-domain links and reserved aliases rejected.

## Testing

30+ JUnit, Mockito and MockMvc tests (94% line coverage) run on every push with GitHub Actions. Run them locally with `./mvnw test`. A 20-request Postman collection is in `docs/`.

## Roadmap

- [x] Unit and MockMvc tests
- [x] Docker Compose
- [x] GitHub Actions CI
- [ ] Concurrency tests with Testcontainers
- [ ] Redis caching for redirects
- [ ] Rate limiting on link creation

## Known limitations

Loopback and private IP addresses are not blocked, expired links are not deleted automatically, and the schema is created by Hibernate rather than a migration tool such as Flyway.
