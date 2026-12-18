package com.bishwajeet.payflow.events;

/**
 * Kafka topic names. Topics are versioned so that a breaking change to an event
 * contract can be rolled out on a new topic while old consumers drain the old one.
 */
public final class Topics {

    public static final String PAYMENT_REQUESTED = "payments.requested.v1";
    public static final String LEDGER_RESULTS = "ledger.results.v1";

    private Topics() {
    }
}
