package com.bishwajeet.payflow.payment.domain;

public enum PaymentStatus {
    /** Accepted by the API, waiting for the ledger to post it. */
    PENDING,
    /** Ledger posted the debit and credit. Final. */
    COMPLETED,
    /** Ledger refused the payment (e.g. insufficient funds). Final. */
    FAILED
}
