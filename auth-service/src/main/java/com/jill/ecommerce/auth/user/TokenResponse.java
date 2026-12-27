package com.jill.ecommerce.auth.user;

public record TokenResponse(String accessToken, long expiresInSeconds) {

}
