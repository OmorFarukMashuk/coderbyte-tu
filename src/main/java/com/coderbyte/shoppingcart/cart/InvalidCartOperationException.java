package com.coderbyte.shoppingcart.cart;

import java.io.Serial;

public class InvalidCartOperationException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidCartOperationException(String message) {
        super(message);
    }
}
