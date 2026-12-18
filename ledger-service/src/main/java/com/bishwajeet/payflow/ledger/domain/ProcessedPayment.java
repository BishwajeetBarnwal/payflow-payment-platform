package com.bishwajeet.payflow.ledger.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.bishwajeet.payflow.events.LedgerStatus;

/**
 * Idempotent-consumer record: the outcome for each payment id the ledger has seen.
 * A redelivered event finds its row here and gets the same answer without posting twice.
 */
@Entity
@Table(name = "processed_payments")
public class ProcessedPayment {

    @Id
    @Column(name = "payment_id")
    private UUID paymentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LedgerStatus status;

    @Column
    private String reason;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected ProcessedPayment() {
        // for JPA
    }

    public ProcessedPayment(UUID paymentId, LedgerStatus status, String reason, Instant processedAt) {
        this.paymentId = paymentId;
        this.status = status;
        this.reason = reason;
        this.processedAt = processedAt;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public LedgerStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
