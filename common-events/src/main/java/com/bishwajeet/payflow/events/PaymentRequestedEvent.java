package com.bishwajeet.payflow.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published by payment-service (via the transactional outbox) when a new payment is accepted.
 * The payment id is used as the Kafka key, so all events for one payment land on the same partition.
 */
public record PaymentRequestedEvent(
        UUID paymentId,
        String payerAccount,
        String payeeAccount,
        BigDecimal amount,
        String currency,
        Instant requestedAt) {
}
