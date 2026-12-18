package com.bishwajeet.payflow.payment.service;

import java.util.UUID;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(UUID id) {
        super("No payment with id " + id);
    }
}
