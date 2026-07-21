package com.coderbyte.shoppingcart.events;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Component
public class OutboxRelay {

    private final OutboxEventRepository eventRepository;
    private final EventSink eventSink;
    private final Clock clock = Clock.systemUTC();

    public OutboxRelay(OutboxEventRepository eventRepository, EventSink eventSink) {
        this.eventRepository = eventRepository;
        this.eventSink = eventSink;
    }

    @Scheduled(fixedDelayString = "${cart.events.relay-delay-ms:1000}")
    @Transactional
    public void publishPendingEvents() {
        for (OutboxEvent event : eventRepository.findUnpublished(50)) {
            eventSink.publish(event.payload());
            eventRepository.markPublished(event.id(), clock.instant());
        }
    }
}
