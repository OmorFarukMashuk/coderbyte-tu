package com.coderbyte.shoppingcart.events;

public interface EventSink {

    void publish(String eventJson);
}
