package com.jill.ecommerce.payment.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.jill.ecommerce.payment.TestcontainersConfiguration;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MockPaymentGatewayTest {

    private static final BigDecimal AMOUNT = new BigDecimal("49.99");

    @Autowired
    PaymentGateway gateway;

    @Autowired
    ProviderChargeRepository repository;

    @Test
    void succeedsWithSuccessToken() {
        String key = newKey();

        assertThat(gateway.charge(key, AMOUNT, "tok_success")).isEqualTo(ChargeStatus.SUCCEEDED);
        assertThat(repository.findById(key)).isPresent();
    }

    @Test
    void returnsFirstResultForRepeatedChargeWithSameKey() {
        String key = newKey();
        gateway.charge(key, AMOUNT, "tok_decline");

        assertThat(gateway.charge(key, AMOUNT, "tok_success")).isEqualTo(ChargeStatus.DECLINED);
    }

    @Test
    void timeoutChargesButLosesResponse() {
        String key = newKey();

        assertThatThrownBy(() -> gateway.charge(key, AMOUNT, "tok_timeout"))
                .isInstanceOf(GatewayTimeoutException.class);

        assertThat(gateway.query(key)).contains(ChargeStatus.SUCCEEDED);
        assertThat(gateway.charge(key, AMOUNT, "tok_timeout")).isEqualTo(ChargeStatus.SUCCEEDED);
    }

    @Test
    void delayedChargeIsPendingUntilQueried() {
        String key = newKey();

        assertThat(gateway.charge(key, AMOUNT, "tok_delayed")).isEqualTo(ChargeStatus.PENDING);
        assertThat(gateway.query(key)).contains(ChargeStatus.SUCCEEDED);
    }

    @Test
    void queryOfUnknownChargeIsEmpty() {
        assertThat(gateway.query(newKey())).isEmpty();
    }

    @Test
    void declinesWithDeclineOrUnknownToken() {
        assertThat(gateway.charge(newKey(), AMOUNT, "tok_decline")).isEqualTo(ChargeStatus.DECLINED);
        assertThat(gateway.charge(newKey(), AMOUNT, "tok_unknown")).isEqualTo(ChargeStatus.DECLINED);
    }

    @Test
    void refundsSucceededChargeOnlyOnce() {
        String key = newKey();
        gateway.charge(key, AMOUNT, "tok_success");

        gateway.refund(key);
        gateway.refund(key);

        assertThat(gateway.query(key)).contains(ChargeStatus.REFUNDED);
    }

    @Test
    void refusesRefundOfDeclinedOrMissingCharge() {
        String declined = newKey();
        gateway.charge(declined, AMOUNT, "tok_decline");

        assertThatThrownBy(() -> gateway.refund(declined)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> gateway.refund(newKey())).isInstanceOf(IllegalStateException.class);
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

}
