package com.jill.ecommerce.inventory.security;

public class InvalidApiKeyException extends RuntimeException {

    public InvalidApiKeyException() {
        super("Missing or invalid internal API key");
    }

}
