# F1 betting service

## Assumptions

- Not a single line was written by me.
- Only the local environment is in scope.
- No observability was added.
- No security or reliability design patterns were applied.
- No automatic documentation tool was added.
- No specific harness, rules, or guardrails were added to this repository.
- It was built only using spec-driven development and reviewed by me.

## Prompt for an agent to run the app

```text
Run this application locally using the Docker Compose instructions in README.md.
Build and start the services, check readiness and the event catalog, and report
the results. Preserve existing database volumes and credentials; do not delete
or reset data. Ask before placing bets or recording outcomes in an existing database.
```

Browse historical Formula 1 events, place gift-credit bets on drivers, and record trusted outcomes to settle those bets.

The service requires `F1_QUOTES_SIGNING_SECRET` to be set to a secret of at
least 32 bytes before startup. For example, provide a securely generated secret
through the deployment's secret manager; do not use a committed or hard-coded
fallback. The value is used to authenticate odds quotes returned by the event
catalog.

## Run the betting service with Docker Compose

Install and start Docker Engine with Docker Compose v2. No host Java, Maven,
PostgreSQL, `.env` file, or manually generated credentials are needed.
The first build needs network access to download container images and Maven
dependencies.

From the repository root, start the API and database:

```bash
docker compose up --build
```

The API is published on host loopback at
[`http://127.0.0.1:18080`](http://127.0.0.1:18080). PostgreSQL is available only
to the Compose network and has no published host port. Compose generates
separate database, quote-signing, and outcome credentials in named volumes.
They are retained, together with betting data, by routine shutdowns.

In another terminal, wait until the API reports `healthy`:

```bash
docker compose ps
```

The API readiness check runs after PostgreSQL is healthy and Spring Boot has
completed its startup migrations. It deliberately sends an unsupported query
parameter and expects HTTP `400`; this checks that the API is serving requests
without depending on OpenF1. To check it directly (requires `curl`), the
following request should also return `400`:

```bash
curl -sS -o /dev/null -w '%{http_code}\n' \
  'http://127.0.0.1:18080/api/events?healthcheck=1'
```

To check the live event catalog separately, request:

```bash
curl -i 'http://127.0.0.1:18080/api/events'
```

Catalog requests use live OpenF1 by default. If OpenF1 is unavailable, the API
can still be healthy while this request returns the existing dependency error.

The seeded demo users each start with EUR 100.00:

| Demo user ID | Initial balance |
| --- | ---: |
| `00000000-0000-4000-8000-000000000001` | EUR 100.00 |
| `00000000-0000-4000-8000-000000000002` | EUR 100.00 |

Trusted local callers can explicitly retrieve the outcome credential with:

```bash
docker compose run --rm --entrypoint /bin/sh credential-init \
  -c 'cat /run/credentials/outcome/F1_OUTCOME_CREDENTIAL'
```

Treat the output as a secret. It is not printed during normal startup.

Stop the stack while preserving the database and credentials:

```bash
docker compose down
```

To deliberately discard all local bets, outcomes, balances, and generated
credentials and start from scratch, remove the named volumes as well:

```bash
docker compose down --volumes
```

If host port `18080` is already in use, choose another loopback port:

```bash
export F1_API_PORT=18081
docker compose up --build
```

The API will then be available at `http://127.0.0.1:18081`.

## Run the betting service manually with Maven

This existing path requires Java 25, Maven 3.9 or later, and a running
PostgreSQL database. Create a local database, then configure Spring Boot's
datasource through its standard environment variables:

```bash
createdb f1_betting
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/f1_betting
export SPRING_DATASOURCE_USERNAME="$USER"
export SPRING_DATASOURCE_PASSWORD=""
```

Flyway applies the database migrations automatically at startup. The initial
migration provisions these demo users with EUR 100.00 each, using
`ON CONFLICT DO NOTHING` so it never resets an existing balance:

| Demo user ID | Initial balance |
| --- | ---: |
| `00000000-0000-4000-8000-000000000001` | EUR 100.00 |
| `00000000-0000-4000-8000-000000000002` | EUR 100.00 |

### Lombok and IDE setup

The Maven build targets Java 25 and configures Lombok 1.18.42 as an explicit
annotation processor. No separate Maven flag is needed; use the normal Maven
build (for example, `mvn clean test`) to generate Lombok code. Because the
compiler plugin explicitly lists annotation processors, add any future
processor to its `annotationProcessorPaths` as well.

For IDE compilation and editor support, import the project as a Maven project
and enable annotation processing. In IntelliJ IDEA, enable **Annotation
processing** under **Settings → Build, Execution, Deployment → Compiler →
Annotation Processors** and install the Lombok plugin if needed. Other IDEs
should use their Lombok integration and honor the Maven processor
configuration.

Configure two separate secrets before starting the application. Each must
contain at least 32 bytes; generate secure values and supply them using your
local secret manager or shell environment. Never commit real values:

```bash
export F1_QUOTES_SIGNING_SECRET="$(openssl rand -hex 32)"
export F1_OUTCOME_CREDENTIAL="$(openssl rand -hex 32)"
mvn spring-boot:run
```

The manual server listens at `http://localhost:8080`. After startup, check
readiness with `curl -sS -o /dev/null -w '%{http_code}\n' 'http://localhost:8080/api/events?healthcheck=1'`;
HTTP `400` means the API is serving requests. Stop Maven with Ctrl+C. Your
PostgreSQL database, balances and bets persist until you explicitly remove them.

`F1_QUOTES_SIGNING_SECRET` signs catalog odds quotes. The trusted caller must
send the separately configured `F1_OUTCOME_CREDENTIAL` in the
`X-Outcome-Credential` header when submitting an outcome.

OpenF1 is configured by default to use `https://api.openf1.org/v1`, with a
budget of 60 requests per minute and a three-second timeout. Override these
settings with Spring Boot environment properties when needed:

| Environment variable | Default |
| --- | --- |
| `F1_PROVIDER_OPENF1_BASE_URL` | `https://api.openf1.org/v1` |
| `F1_PROVIDER_OPENF1_MAX_REQUESTS` | `60` |
| `F1_PROVIDER_OPENF1_REQUEST_WINDOW` | `PT1M` |
| `F1_PROVIDER_OPENF1_TIMEOUT` | `PT3S` |
| `F1_PROVIDER_NAMESPACE` | `openf1` |

The event catalog is available at `GET /api/events`; see
[`openapi/openapi.yaml`](openapi/openapi.yaml) for request formats and the
remaining endpoints.

## Betting walkthrough

These examples require `curl` and a running service. Set the address for your
startup path (adjust it if you changed the port):

```bash
BASE=http://127.0.0.1:18080  # Compose; use http://localhost:8080 for Maven
curl -sS "$BASE/api/events"
```

### Filter and paginate events

Filters are optional and can be combined. Session type and country are
case-insensitive exact matches. `--data-urlencode` encodes the bracketed query
parameter names for `curl`.

```bash
# Races from 2023
curl -sS -G "$BASE/api/events" \
  --data-urlencode 'filters[sessionType][$eqi]=Race' \
  --data-urlencode 'filters[year][$eq]=2023'

# Belgian races from 2023, two events per page
curl -sS -G "$BASE/api/events" \
  --data-urlencode 'filters[sessionType][$eqi]=race' \
  --data-urlencode 'filters[year][$eq]=2023' \
  --data-urlencode 'filters[country][$eqi]=belgium' \
  --data-urlencode 'pagination[page]=1' \
  --data-urlencode 'pagination[pageSize]=2'

# Request the next page
curl -sS -G "$BASE/api/events" \
  --data-urlencode 'filters[year][$eq]=2023' \
  --data-urlencode 'pagination[page]=2' \
  --data-urlencode 'pagination[pageSize]=2'
```

The response's `meta.pagination` reports the page, page size, page count, and
total number of matching events. The last request pages through all 2023
events, not just Belgian races; include the other filters to continue that
filtered listing.

### Place and settle a bet

The `data` array contains historical events and their `driverMarket` entries.
Select a finished, non-cancelled event whose `bettingState` is `OPEN` and a
driver with a `quote`; closed events have no usable quotes and unavailable
markets cannot be wagered on. Copy that event's `documentId`, the driver's
`driverNumber`, and that same driver's `quote.token` into the variables below.
Use actual response values, not the placeholders. Quotes expire after 15
minutes; fetch a fresh catalog if necessary. Odds are shown in the market but
the token, not a client-supplied odds value, locks the accepted price.

```bash
EVENT_ID='REPLACE_WITH_EVENT_DOCUMENT_ID'
DRIVER_NUMBER=1 # replace with the selected driver's number
QUOTE_TOKEN='REPLACE_WITH_QUOTE_TOKEN'
IDEMPOTENCY_KEY="$(openssl rand -hex 16)"
curl -i -X POST "$BASE/api/bets" \
  -H 'Content-Type: application/json' \
  -H "Idempotency-Key: $IDEMPOTENCY_KEY" \
  --data "{\"data\":{\"userId\":\"00000000-0000-4000-8000-000000000001\",\"eventDocumentId\":\"$EVENT_ID\",\"driverNumber\":$DRIVER_NUMBER,\"stakeEur\":\"12.50\",\"quoteToken\":\"$QUOTE_TOKEN\"}}"
```

An accepted bet returns HTTP `201`, a pending bet `documentId`, `acceptedOdds`,
and `balanceEur`. For a demo user with its initial EUR 100.00 balance, the
EUR 12.50 stake leaves EUR 87.50. Keep the key and exact payload for retries:
an identical accepted request returns the original confirmation without another
debit, even after expiry; reusing the key for a different payload is rejected.
Generate a new key for each new bet.

For a trusted outcome, set `OUTCOME_CREDENTIAL` to the separate outcome secret.
For Compose, retrieve it into your shell without printing it:

```bash
OUTCOME_CREDENTIAL="$(docker compose run --rm --entrypoint /bin/sh credential-init \
  -c 'cat /run/credentials/outcome/F1_OUTCOME_CREDENTIAL')"
```

For Maven, use `OUTCOME_CREDENTIAL="$F1_OUTCOME_CREDENTIAL"` in the shell
where you configured it. Keep the value private and do not commit it. For the
same finished event, set the verified winning participant's driver number:

```bash
WINNER_NUMBER=1 # replace with the actual winning participant
curl -i -X PUT "$BASE/api/events/$EVENT_ID/outcome" \
  -H 'Content-Type: application/json' \
  -H "X-Outcome-Credential: $OUTCOME_CREDENTIAL" \
  --data "{\"data\":{\"winningDriverNumber\":$WINNER_NUMBER}}"
```

HTTP `200` reports the event, winner, won and lost bet counts, and
`totalCreditedEur`. A winning bet credits the stake multiplied by accepted
odds; a losing bet pays nothing and incurs no further debit. Repeating the
same outcome returns the original result without paying twice; a different
winner is rejected. Settlement closes the event to further bets.

### Try rejected requests

These requests demonstrate validation without creating bets or outcomes:

```bash
# Unsupported catalog filter: HTTP 400
curl -i -G "$BASE/api/events" \
  --data-urlencode 'filters[country][$contains]=Belg'

# Outcome without the trusted credential: HTTP 401
# EVENT_ID must contain a catalog documentId.
curl -i -X PUT "$BASE/api/events/$EVENT_ID/outcome" \
  -H 'Content-Type: application/json' \
  --data '{"data":{"winningDriverNumber":1}}'
```

The catalog depends on OpenF1 data: a healthy service can still return HTTP
`503` if the provider is unavailable. Retry when provider data is available;
an empty market or a previously settled event cannot complete this walkthrough.
See the [OpenAPI contract](openapi/openapi.yaml) for filters, response schemas,
and errors.
