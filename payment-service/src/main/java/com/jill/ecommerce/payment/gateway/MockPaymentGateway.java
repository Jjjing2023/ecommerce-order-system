package com.jill.ecommerce.payment.gateway;

import java.math.BigDecimal;
import java.util.Optional;

import org.aspectj.apache.bcel.classfile.Module.Provide;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class MockPaymentGateway implements PaymentGateway {
    private static final Logger log = LoggerFactory.getLogger(MockPaymentGateway.class);

    private final ProviderChargeRepository repository;

    public MockPaymentGateway(ProviderChargeRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = GatewayTimeoutException.class)
    public ChargeStatus charge(String idempotencyKey, BigDecimal amount, String paymentToken) {
        Optional<ProviderCharge> existing = repository.findById(idempotencyKey);
        if (existing.isPresent()) {
            log.info("Provider returned existing charge {} with status {}", idempotencyKey, existing.get().getStatus());
            return existing.get().getStatus();
        }

        ChargeStatus status = switch (paymentToken) {
            case "tok_success", "tok_timeout" -> ChargeStatus.SUCCEEDED;
            case "tok_delayed" -> ChargeStatus.PENDING;
            default -> ChargeStatus.DECLINED;
        };
        repository.save(new ProviderCharge(idempotencyKey, amount, paymentToken, status));
        log.info("Provider recorded charge {} of {} with status {}", idempotencyKey, amount, status);

        if ("tok_timeout".equals(paymentToken)) {
            throw new GatewayTimeoutException(idempotencyKey);
        }
        return status;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<ChargeStatus> query(String idempotencyKey) {
        return repository.findById(idempotencyKey).map(charge -> {
            charge.settle();
            return charge.getStatus();
        });
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void refund(String idempotencyKey) {
        ProviderCharge charge = repository.findById(idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("No charge " + idempotencyKey + " to refund"));
        charge.refund();
        log.info("Provider refunded charge {}", idempotencyKey);
    }
}