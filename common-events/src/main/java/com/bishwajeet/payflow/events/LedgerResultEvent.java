package com.bishwajeet.payflow.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Published by ledger-service once a payment has been posted (APPROVED) or refused (REJECTED).
 * payment-service consumes it to finish the saga.
 */
public record LedgerResultEvent(
        UUID paymentId,
        LedgerStatus status,
        String reason,
        Instant processedAt) {

    public static LedgerResultEvent approved(UUID paymentId, Instant at) {
        return new LedgerResultEvent(paymentId, LedgerStatus.APPROVED, null, at);
    }

    public static LedgerResultEvent rejected(UUID paymentId, String reason, Instant at) {
        return new LedgerResultEvent(paymentId, LedgerStatus.REJECTED, reason, at);
    }
}
