package com.coderbyte.shoppingcart.cart;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public record CartResponse(List<CartItem> items, BigDecimal total) {

    public static CartResponse from(List<CartItem> items) {
        List<CartItem> requiredItems = Objects.requireNonNull(
                items, "Cart items must not be null"
        );
        BigDecimal total = BigDecimal.ZERO;

        for (CartItem item : requiredItems) {
            CartItem requiredItem = Objects.requireNonNull(
                    item, "Cart items must not contain null values"
            );
            BigDecimal lineTotal = Objects.requireNonNull(
                    requiredItem.lineTotal(), "Line total must not be null"
            );
            total = total.add(lineTotal);
        }

        return new CartResponse(requiredItems, total);
    }
}
