# Time Deposit Refactoring Kata — solution

Solution to the [XA Bank time deposit take-home](https://github.com/ikigai-digital/time-deposit-take-home-kata/blob/c4ea358/README.md) (original task text), in [`java/`](java/): Java 17, Spring Boot 3.5, PostgreSQL, Flyway, Testcontainers, hexagonal architecture.

- **Run it and trigger both endpoints from Swagger UI:** [`java/README.md`](java/README.md)
- **Quick start** (from `java/`, Docker running): `docker compose up -d`, then `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`, then open http://localhost:8080/swagger-ui/index.html
- **Endpoints:** `GET /time-deposits`, `POST /time-deposits/balance-updates`
- **Design, assumptions, scalability, limitations:** [`docs/DESIGN.md`](docs/DESIGN.md); analysis of the legacy code: [`docs/ANALYSIS.md`](docs/ANALYSIS.md)
- **AI-assisted workflow:** [`docs/AI_ASSISTED_DEVELOPMENT.md`](docs/AI_ASSISTED_DEVELOPMENT.md); harness in [`CLAUDE.md`](CLAUDE.md), [`.claude/`](.claude/), [`docs/ai/`](docs/ai/)
- **CI:** full build with PostgreSQL integration tests on Linux, `mvnw.cmd` build and unit tests on Windows ([`.github/workflows/build.yml`](.github/workflows/build.yml))
