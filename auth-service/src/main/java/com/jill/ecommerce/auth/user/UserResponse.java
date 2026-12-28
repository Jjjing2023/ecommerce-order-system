package com.jill.ecommerce.auth.user;

import java.util.UUID;

public record UserResponse(UUID id, String email, Role role, String address, String phone) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole(), user.getAddress(), user.getPhone());
    }

}
