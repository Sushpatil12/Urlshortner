<!-- Put this badge right under the "# URL Shortener" title in README.md -->
![CI](https://github.com/Sushpatil12/Urlshortner/actions/workflows/ci.yml/badge.svg)

<!-- Add this section to README.md under "Running locally" -->
### Run with Docker (no Java or PostgreSQL needed)

```bash
docker compose up --build
```

The app starts on `http://localhost:8080` with its own PostgreSQL. Swagger UI is at `http://localhost:8080/swagger-ui.html`. Stop it with `docker compose down` (add `-v` to also delete the database data).

To use a different database password, create a `.env` file next to `docker-compose.yml`:

```
DB_USERNAME=postgres
DB_PASSWORD=choose-a-password
```
