package com.coderbyte.shoppingcart.cart;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record CartItem(
        String sku,
        String name,
        BigDecimal unitPrice,
        int quantity
) {
    @JsonProperty("lineTotal")
    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
