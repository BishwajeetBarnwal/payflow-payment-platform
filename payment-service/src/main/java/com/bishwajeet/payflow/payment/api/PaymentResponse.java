package com.bishwajeet.payflow.payment.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.bishwajeet.payflow.payment.domain.Payment;
import com.bishwajeet.payflow.payment.domain.PaymentStatus;

public record PaymentResponse(
        UUID id,
        PaymentStatus status,
        String payerAccount,
        String payeeAccount,
        BigDecimal amount,
        String currency,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getStatus(),
                payment.getPayerAccount(),
                payment.getPayeeAccount(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getFailureReason(),
                payment.getCreatedAt(),
                payment.getUpdatedAt());
    }
}
