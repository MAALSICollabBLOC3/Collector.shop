package com.collector.catalogue.evenement;

/** Message Kafka illisible ou incomplet : le relire ne changerait rien, il est ignoré. */
public class MessageInvalideException extends RuntimeException {

    public MessageInvalideException(String message) {
        super(message);
    }

    public MessageInvalideException(String message, Throwable cause) {
        super(message, cause);
    }
}
