package com.coderbyte.shoppingcart.events;

import java.time.Instant;
import java.util.UUID;

public record OutboxEvent(
        UUID id,
        String type,
        String aggregateId,
        Instant occurredAt,
        String payload
) {
}
