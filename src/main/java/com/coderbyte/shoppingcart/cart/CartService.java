package com.coderbyte.shoppingcart.cart;

import com.coderbyte.shoppingcart.events.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class CartService {

    private static final int MAX_ITEM_QUANTITY = 10_000;

    private final CartRepository cartRepository;
    private final OutboxEventRepository eventRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public CartService(
            CartRepository cartRepository,
            OutboxEventRepository eventRepository,
            ObjectMapper objectMapper
    ) {
        this.cartRepository = cartRepository;
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
        this.clock = Clock.systemUTC();
    }

    @Transactional(readOnly = true)
    public CartResponse getCart() {
        return CartResponse.from(cartRepository.findAll());
    }

    @Transactional
    public CartItem addItem(AddCartItemRequest request) {
        CartItem item = cartRepository.findBySku(request.sku())
                .map(existing -> addQuantity(existing, request.quantity()))
                .orElseGet(() -> new CartItem(
                        request.sku(), request.name(), request.unitPrice(), request.quantity()
                ));

        cartRepository.save(item);
        saveEvent("CartItemAdded", item.sku(), Map.of(
                "sku", item.sku(),
                "quantityAdded", request.quantity(),
                "quantityInCart", item.quantity(),
                "unitPrice", item.unitPrice()
        ));
        return item;
    }

    @Transactional
    public void removeItem(String sku) {
        CartItem existing = cartRepository.findBySku(sku)
                .orElseThrow(() -> new CartItemNotFoundException(sku));

        cartRepository.deleteBySku(sku);
        saveEvent("CartItemRemoved", sku, Map.of(
                "sku", sku,
                "quantityRemoved", existing.quantity()
        ));
    }

    private CartItem addQuantity(CartItem existing, int quantityToAdd) {
        try {
            int newQuantity = Math.addExact(existing.quantity(), quantityToAdd);
            if (newQuantity > MAX_ITEM_QUANTITY) {
                throw new InvalidCartOperationException(
                        "A cart line cannot contain more than " + MAX_ITEM_QUANTITY + " items"
                );
            }
            return new CartItem(existing.sku(), existing.name(), existing.unitPrice(), newQuantity);
        } catch (ArithmeticException exception) {
            throw new InvalidCartOperationException("The resulting quantity is too large");
        }
    }

    private void saveEvent(String type, String sku, Map<String, Object> data) {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = clock.instant();

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("eventType", type);
        envelope.put("eventVersion", 1);
        envelope.put("occurredAt", occurredAt);
        envelope.put("cartId", "default");
        envelope.put("data", data);

        try {
            eventRepository.save(eventId, type, sku, occurredAt, objectMapper.writeValueAsString(envelope));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize cart event", exception);
        }
    }
}
