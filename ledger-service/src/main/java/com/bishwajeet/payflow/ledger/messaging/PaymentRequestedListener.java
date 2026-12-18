package com.bishwajeet.payflow.ledger.messaging;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.bishwajeet.payflow.events.LedgerResultEvent;
import com.bishwajeet.payflow.events.PaymentRequestedEvent;
import com.bishwajeet.payflow.events.Topics;
import com.bishwajeet.payflow.ledger.service.LedgerService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Consumes payment requests, posts them and replies with the outcome.
 * The database work commits before the reply is sent. If sending fails, Kafka redelivers the
 * request, LedgerService finds the stored outcome, and the same reply is sent again.
 */
@Component
public class PaymentRequestedListener {

    private final LedgerService ledgerService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public PaymentRequestedListener(LedgerService ledgerService, KafkaTemplate<String, String> kafkaTemplate,
                                    ObjectMapper objectMapper) {
        this.ledgerService = ledgerService;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = Topics.PAYMENT_REQUESTED, groupId = "ledger-service")
    public void onPaymentRequested(String payload) throws JsonProcessingException {
        PaymentRequestedEvent event = objectMapper.readValue(payload, PaymentRequestedEvent.class);
        LedgerResultEvent result = ledgerService.process(event);
        kafkaTemplate.send(Topics.LEDGER_RESULTS, event.paymentId().toString(),
                objectMapper.writeValueAsString(result)).join();
    }
}
