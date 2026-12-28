package com.jill.ecommerce.auth.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateDeliveryInfoRequest(
        @NotBlank @Size(max = 200) String address,
        @NotBlank @Size(max = 30) String phone) {

}
