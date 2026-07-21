package com.coderbyte.shoppingcart.cart;

import java.io.Serial;

public class CartItemNotFoundException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public CartItemNotFoundException(String sku) {
        super("No cart item exists with SKU '" + sku + "'");
    }
}
