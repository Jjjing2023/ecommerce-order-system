package com.jill.ecommerce.inventory.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class InternalApiKeyInterceptorTest {
    @Test
    void rejectsBlankApiKeyAtStartUp() {
        assertThatThrownBy(() -> new InternalApiKeyInterceptor(" ")).isInstanceOf(IllegalStateException.class);
    }

}
