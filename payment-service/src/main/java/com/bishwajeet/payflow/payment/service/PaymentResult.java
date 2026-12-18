package com.bishwajeet.payflow.payment.service;

import com.bishwajeet.payflow.payment.domain.Payment;

/**
 * @param created true when this call created the payment, false when it was an idempotent replay
 */
public record PaymentResult(Payment payment, boolean created) {
}
