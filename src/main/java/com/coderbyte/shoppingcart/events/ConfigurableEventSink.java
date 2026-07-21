package com.coderbyte.shoppingcart.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Objects;

@Component
public class ConfigurableEventSink implements EventSink {

    private static final Logger logger = LoggerFactory.getLogger(ConfigurableEventSink.class);

    private final RestClient restClient;
    private final String webhookUrl;

    public ConfigurableEventSink(
            RestClient.Builder restClientBuilder,
            @Value("${cart.events.webhook-url:}") String webhookUrl,
            @Value("${cart.events.connect-timeout:2s}") Duration connectTimeout,
            @Value("${cart.events.read-timeout:5s}") Duration readTimeout
    ) {
        RestClient.Builder requiredBuilder = Objects.requireNonNull(
                restClientBuilder, "RestClient builder must not be null"
        );
        Duration requiredConnectTimeout = Objects.requireNonNull(
                connectTimeout, "Connect timeout must not be null"
        );
        Duration requiredReadTimeout = Objects.requireNonNull(
                readTimeout, "Read timeout must not be null"
        );

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(requiredConnectTimeout);
        requestFactory.setReadTimeout(requiredReadTimeout);

        this.restClient = requiredBuilder.requestFactory(requestFactory).build();
        this.webhookUrl = Objects.requireNonNull(
                webhookUrl, "Webhook URL configuration must not be null"
        );
    }

    @Override
    public void publish(String eventJson) {
        String requiredEventJson = Objects.requireNonNull(
                eventJson, "Event JSON must not be null"
        );
        String configuredWebhookUrl = Objects.requireNonNull(
                webhookUrl, "Webhook URL configuration must not be null"
        );

        if (configuredWebhookUrl.isBlank()) {
            logger.info("cart-event={}", requiredEventJson);
            return;
        }

        restClient.post()
                .uri(configuredWebhookUrl)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(requiredEventJson)
                .retrieve()
                .toBodilessEntity();
    }
}
