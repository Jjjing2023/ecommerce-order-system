package com.jill.ecommerce.payment.payment;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PaymentReconciliationJobTest {
    PaymentRepository paymentRepository = mock(PaymentRepository.class);
    PaymentService paymentService = mock(PaymentService.class);
    PaymentReconciliationJob job = new PaymentReconciliationJob(paymentRepository, paymentService);

    @Test
    void reconcilesEveryUnknownPaymentEvenIfOneFails() {
        Payment first = new Payment(UUID.randomUUID(), new BigDecimal("49.99"), "tok_timeout");
        Payment second = new Payment(UUID.randomUUID(), new BigDecimal("49.99"), "tok_delayed");
        when(paymentRepository.findTop100ByStatusOrderByUpdatedAtAsc(PaymentStatus.UNKNOWN))
                .thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("Provider unavailable")).when(paymentService).reconcile(first);

        job.reconcileUnknownPayments();

        verify(paymentService).reconcile(first);
        verify(paymentService).reconcile(second);
    }

}
