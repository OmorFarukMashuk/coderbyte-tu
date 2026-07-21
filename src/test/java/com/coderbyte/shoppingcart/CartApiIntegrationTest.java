package com.coderbyte.shoppingcart;

import com.coderbyte.shoppingcart.events.OutboxRelay;
import com.coderbyte.shoppingcart.events.EventSink;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cart-test;DB_CLOSE_DELAY=-1",
        "cart.events.relay-delay-ms=600000"
})
@AutoConfigureMockMvc
class CartApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxRelay outboxRelay;

    @MockitoBean
    private EventSink eventSink;

    @BeforeEach
    void clearDatabase() {
        reset(eventSink);
        jdbcTemplate.update("DELETE FROM outbox_events");
        jdbcTemplate.update("DELETE FROM cart_items");
    }

    @Test
    void addsListsAndRemovesAnItem() throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .contentType("application/json")
                        .content("""
                                {
                                  "sku": "coffee-001",
                                  "name": "Coffee beans",
                                  "unitPrice": 12.50,
                                  "quantity": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("coffee-001"))
                .andExpect(jsonPath("$.quantity").value(2));

        mockMvc.perform(post("/api/cart/items")
                        .contentType("application/json")
                        .content("""
                                {
                                  "sku": "coffee-001",
                                  "name": "Coffee beans",
                                  "unitPrice": 12.50,
                                  "quantity": 1
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantity").value(3));

        mockMvc.perform(get("/api/cart/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].lineTotal").value(37.5))
                .andExpect(jsonPath("$.total").value(37.5));

        mockMvc.perform(delete("/api/cart/items/coffee-001"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        mockMvc.perform(get("/api/cart/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(0));

        outboxRelay.publishPendingEvents();

        Integer eventCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events", Integer.class
        );
        assertThat(eventCount).isEqualTo(3);

        Integer publishedEventCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE published_at IS NOT NULL", Integer.class
        );
        assertThat(publishedEventCount).isEqualTo(3);
        verify(eventSink, times(3)).publish(anyString());

        String removedEvent = jdbcTemplate.queryForObject(
                "SELECT payload FROM outbox_events WHERE event_type = 'CartItemRemoved'", String.class
        );
        assertThat(removedEvent)
                .contains("\"eventId\"")
                .contains("\"eventVersion\":1")
                .contains("\"sku\":\"coffee-001\"");
    }

    @Test
    void rejectsInvalidInput() throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .contentType("application/json")
                        .content("""
                                {
                                  "sku": "",
                                  "name": "Coffee beans",
                                  "unitPrice": -1,
                                  "quantity": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.sku").exists())
                .andExpect(jsonPath("$.errors.unitPrice").exists())
                .andExpect(jsonPath("$.errors.quantity").exists());
    }

    @Test
    void removingAnUnknownItemReturnsNotFound() throws Exception {
        mockMvc.perform(delete("/api/cart/items/not-there"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No cart item exists with SKU 'not-there'"));
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .contentType("application/json")
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("The request body contains malformed JSON"));
    }

    @Test
    void failedEventDeliveryRemainsPendingAndCanBeRetried() throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .contentType("application/json")
                        .content("""
                                {
                                  "sku": "book-001",
                                  "name": "Java Book",
                                  "unitPrice": 25.00,
                                  "quantity": 1
                                }
                                """))
                .andExpect(status().isCreated());

        doThrow(new RuntimeException("Event sink unavailable"))
                .doNothing()
                .when(eventSink).publish(anyString());

        assertThatThrownBy(outboxRelay::publishPendingEvents)
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Event sink unavailable");

        assertThat(publishedEventCount()).isZero();

        outboxRelay.publishPendingEvents();

        assertThat(publishedEventCount()).isEqualTo(1);
        verify(eventSink, times(2)).publish(anyString());
    }

    @Test
    void healthEndpointReportsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    private int publishedEventCount() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE published_at IS NOT NULL", Integer.class
        );
        return Objects.requireNonNull(
                count, "COUNT query unexpectedly returned null"
        ).intValue();
    }
}
