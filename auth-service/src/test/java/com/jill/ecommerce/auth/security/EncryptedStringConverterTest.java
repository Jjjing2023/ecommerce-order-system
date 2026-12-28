package com.jill.ecommerce.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class EncryptedStringConverterTest {

    private static final String TEST_KEY = "u+34w0J0baJI9k6xrg6wdAAvZ12xH4xUNJ/0vM7lvmo=";

    private final EncryptedStringConverter converter = new EncryptedStringConverter(TEST_KEY);

    @Test
    void encryptsWithRandomIvAndDecryptsBack() {
        String first = converter.convertToDatabaseColumn("1 Main St");
        String second = converter.convertToDatabaseColumn("1 Main St");

        assertThat(first).doesNotContain("Main");
        assertThat(first).isNotEqualTo(second);
        assertThat(converter.convertToEntityAttribute(first)).isEqualTo("1 Main St");
        assertThat(converter.convertToEntityAttribute(second)).isEqualTo("1 Main St");
    }

    @Test
    void keepsNullAsNull() {
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
    }

    @Test
    void rejectsTamperedCiphertext() {
        byte[] bytes = Base64.getDecoder().decode(converter.convertToDatabaseColumn("1 Main St"));
        bytes[bytes.length - 1] ^= 1;
        String tampered = Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> converter.convertToEntityAttribute(tampered))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsKeyThatIsNot32Bytes() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new EncryptedStringConverter(shortKey))
                .isInstanceOf(IllegalArgumentException.class);
    }

}
