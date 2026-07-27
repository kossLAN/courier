# Stalwart integration environment

The integration environment pins Stalwart and its management CLI. It creates
two synthetic accounts in the reserved `android-mail.test` domain:

- `organizer@android-mail.test` / `integration-password`
- `attendee@android-mail.test` / `integration-password`

Start and seed a fresh server:

```sh
docker compose -f docker/docker-compose.yml down -v
docker/seed-stalwart.sh
./gradlew integrationTest
```

The seed command first starts Stalwart's management-only recovery listener,
applies `bootstrap.ndjson`, then recreates the service in normal mode. Tests
create and remove their own application data. To point the Gradle suite at a
different seeded server, set `STALWART_URL`, `STALWART_TEST_USER`, and
`STALWART_TEST_PASSWORD`.
