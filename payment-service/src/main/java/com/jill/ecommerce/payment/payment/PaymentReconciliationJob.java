package com.jill.ecommerce.payment.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciliationJob.class);

    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;

    public PaymentReconciliationJob(PaymentRepository paymentRepository, PaymentService paymentService) {
        this.paymentRepository = paymentRepository;
        this.paymentService = paymentService;
    }

    @Scheduled(fixedDelayString = "${payment.reconciliation-interval}", initialDelayString = "${payment.reconciliation-interval}")
    public void reconcileUnknownPayments() {
        for (Payment payment : paymentRepository.findTop100ByStatusOrderByUpdatedAtAsc(PaymentStatus.UNKNOWN)) {
            try {
                paymentService.reconcile(payment);
            } catch (RuntimeException e) {
                log.warn("Reconciliation of payment for order {} failed; it will be retried", payment.getOrderId(), e);
            }
        }
    }

}
