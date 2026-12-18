package com.bishwajeet.payflow.payment.messaging;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.bishwajeet.payflow.events.LedgerResultEvent;
import com.bishwajeet.payflow.events.Topics;
import com.bishwajeet.payflow.payment.service.PaymentService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class LedgerResultListener {

    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    public LedgerResultListener(PaymentService paymentService, ObjectMapper objectMapper) {
        this.paymentService = paymentService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = Topics.LEDGER_RESULTS, groupId = "payment-service")
    public void onLedgerResult(String payload) throws JsonProcessingException {
        paymentService.applyLedgerResult(objectMapper.readValue(payload, LedgerResultEvent.class));
    }
}
