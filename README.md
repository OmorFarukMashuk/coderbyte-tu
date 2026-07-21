# Shopping cart

A deliberately small Java 17 / Spring Boot REST service. It supports one cart,
stores it in a file-backed H2 database, and records/publishes JSON domain events
using a transactional outbox.

## Run it

Prerequisites: Java 17. The Maven wrapper is included, so a separate Maven
installation is not required.

```bash
./mvnw spring-boot:run
```

The database is stored under `./data` and therefore survives an application
restart. Run the tests with:

```bash
./mvnw test
```

The health check includes database connectivity and exposes no internal details:

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

## API

Add an item:

```bash
curl -i -X POST http://localhost:8080/api/cart/items \
  -H 'Content-Type: application/json' \
  -d '{"sku":"coffee-001","name":"Coffee beans","unitPrice":12.50,"quantity":2}'
```

Adding the same SKU again increases its quantity. The stored name and price are
kept; in a larger system these would normally come from a product/catalogue
service rather than from the caller.

List the cart:

```bash
curl http://localhost:8080/api/cart/items
```

Example response:

```json
{
  "items": [
    {
      "sku": "coffee-001",
      "name": "Coffee beans",
      "unitPrice": 12.50,
      "quantity": 2,
      "lineTotal": 25.00
    }
  ],
  "total": 25.00
}
```

Remove the complete line item:

```bash
curl -i -X DELETE http://localhost:8080/api/cart/items/coffee-001
```

Successful deletion returns `204 No Content`; an unknown SKU returns `404`.

## Downstream event publishing

Every add/remove transaction (`CartItemAdded` and `CartItemRemoved`) writes both
the cart change and a JSON event to the `outbox_events` table. A background relay
publishes pending events. By default it emits them as structured application
logs, which is easy to demonstrate locally.
To send each event as an HTTP `POST` to a real receiver, configure a webhook:

```bash
CART_EVENTS_WEBHOOK_URL=http://localhost:9090/events ./mvnw spring-boot:run
```

Webhook calls have a two-second connection timeout and a five-second read
timeout so an unavailable consumer cannot block the relay indefinitely. Override
them when needed with `CART_EVENTS_CONNECT_TIMEOUT` and
`CART_EVENTS_READ_TIMEOUT`, using values such as `500ms` or `10s`.

Example event:

```json
{
  "eventId": "f9de55a4-7aa2-40c6-b177-9f8a68e44671",
  "eventType": "CartItemAdded",
  "eventVersion": 1,
  "occurredAt": "2026-07-21T15:00:00Z",
  "cartId": "default",
  "data": {
    "sku": "coffee-001",
    "quantityAdded": 2,
    "quantityInCart": 2,
    "unitPrice": 12.50
  }
}
```

The outbox matters because saving a cart row and directly calling another
service creates a failure gap: one can succeed while the other fails. Here they
are committed together. If publishing fails, the event remains pending and the
relay retries it. Delivery is therefore **at least once**, so a consumer should
deduplicate using `eventId`.

```text
REST request -> CartService -> H2 (cart row + outbox event)
                                  |
                             OutboxRelay -> JSON log or HTTP webhook
```

## Design and trade-offs

The code is split into HTTP (`CartController`), business logic (`CartService`),
database access (`CartRepository`), and event delivery (`EventSink` and
`OutboxRelay`). The event transport sits behind an interface, so replacing the
webhook/log implementation does not change cart business logic.

This is intentionally scoped for a two-hour exercise:

- There is one cart called `default`, with no users or authentication.
- H2 is appropriate for a runnable demonstration, not a horizontally scaled
  production service.
- A delete removes the whole SKU line; there is no decrement endpoint.
- Prices are accepted from the client only to keep the example self-contained.
- Published outbox rows are retained for inspection; production needs an archive
  or cleanup policy.
- API validation errors, malformed JSON, missing items, health reporting, and
  failed-event retry behavior are covered by integration tests.
