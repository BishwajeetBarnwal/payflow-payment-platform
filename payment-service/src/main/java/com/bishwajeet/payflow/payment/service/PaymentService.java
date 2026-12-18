package com.bishwajeet.payflow.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bishwajeet.payflow.events.LedgerResultEvent;
import com.bishwajeet.payflow.events.LedgerStatus;
import com.bishwajeet.payflow.events.PaymentRequestedEvent;
import com.bishwajeet.payflow.events.Topics;
import com.bishwajeet.payflow.payment.api.CreatePaymentRequest;
import com.bishwajeet.payflow.payment.domain.OutboxEvent;
import com.bishwajeet.payflow.payment.domain.OutboxEventRepository;
import com.bishwajeet.payflow.payment.domain.Payment;
import com.bishwajeet.payflow.payment.domain.PaymentRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final OutboxEventRepository outbox;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, OutboxEventRepository outbox,
                          ObjectMapper objectMapper, Clock clock) {
        this.payments = payments;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * Creates a payment and its outbox event in one transaction.
     * Replaying the same key with the same body returns the original payment.
     */
    @Transactional
    public PaymentResult initiate(String idempotencyKey, CreatePaymentRequest request) {
        String requestHash = hash(request);

        Optional<Payment> existing = payments.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            if (!existing.get().getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(idempotencyKey);
            }
            return new PaymentResult(existing.get(), false);
        }

        if (request.payerAccount().equals(request.payeeAccount())) {
            throw new InvalidPaymentException("Payer and payee accounts must be different");
        }

        Instant now = clock.instant();
        Payment payment = Payment.initiate(idempotencyKey, requestHash, request.payerAccount(),
                request.payeeAccount(), request.amount(), request.currency(), now);
        payments.save(payment);

        PaymentRequestedEvent event = new PaymentRequestedEvent(payment.getId(), payment.getPayerAccount(),
                payment.getPayeeAccount(), payment.getAmount(), payment.getCurrency(), now);
        outbox.save(OutboxEvent.of(payment.getId(), Topics.PAYMENT_REQUESTED,
                payment.getId().toString(), toJson(event), now));

        log.info("Payment {} accepted ({} {} from {} to {})", payment.getId(), payment.getAmount(),
                payment.getCurrency(), payment.getPayerAccount(), payment.getPayeeAccount());
        return new PaymentResult(payment, true);
    }

    /** Last step of the saga. Safe to call more than once for the same payment. */
    @Transactional
    public void applyLedgerResult(LedgerResultEvent result) {
        Optional<Payment> found = payments.findById(result.paymentId());
        if (found.isEmpty()) {
            log.warn("Ledger result for unknown payment {} ignored", result.paymentId());
            return;
        }
        Payment payment = found.get();
        Instant now = clock.instant();
        boolean changed = result.status() == LedgerStatus.APPROVED
                ? payment.complete(now)
                : payment.fail(result.reason(), now);
        if (changed) {
            log.info("Payment {} is now {}", payment.getId(), payment.getStatus());
        } else {
            log.debug("Duplicate ledger result for payment {} ignored", payment.getId());
        }
    }

    @Transactional(readOnly = true)
    public Payment get(UUID id) {
        return payments.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
    }

    private String toJson(Object event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise event", e);
        }
    }

    static String hash(CreatePaymentRequest request) {
        String canonical = String.join("|",
                request.payerAccount(),
                request.payeeAccount(),
                request.amount().stripTrailingZeros().toPlainString(),
                request.currency());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
