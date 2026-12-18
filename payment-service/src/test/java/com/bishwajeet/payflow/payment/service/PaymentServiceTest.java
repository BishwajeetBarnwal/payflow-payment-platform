package com.bishwajeet.payflow.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bishwajeet.payflow.events.LedgerResultEvent;
import com.bishwajeet.payflow.events.Topics;
import com.bishwajeet.payflow.payment.api.CreatePaymentRequest;
import com.bishwajeet.payflow.payment.domain.OutboxEvent;
import com.bishwajeet.payflow.payment.domain.OutboxEventRepository;
import com.bishwajeet.payflow.payment.domain.Payment;
import com.bishwajeet.payflow.payment.domain.PaymentRepository;
import com.bishwajeet.payflow.payment.domain.PaymentStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    @Mock
    private PaymentRepository payments;
    @Mock
    private OutboxEventRepository outbox;

    private PaymentService service;

    private final CreatePaymentRequest request =
            new CreatePaymentRequest("GB-ACC-001", "GB-ACC-002", new BigDecimal("125.50"), "GBP");

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        service = new PaymentService(payments, outbox, mapper, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void newPaymentIsSavedWithAnOutboxEvent() {
        when(payments.findByIdempotencyKey("key-1")).thenReturn(Optional.empty());

        PaymentResult result = service.initiate("key-1", request);

        assertThat(result.created()).isTrue();
        assertThat(result.payment().getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(payments).save(result.payment());

        ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(event.capture());
        assertThat(event.getValue().getTopic()).isEqualTo(Topics.PAYMENT_REQUESTED);
        assertThat(event.getValue().getEventKey()).isEqualTo(result.payment().getId().toString());
        assertThat(event.getValue().getPayload()).contains("GB-ACC-001").contains("125.5");
    }

    @Test
    void sameKeyAndSameBodyReturnsTheOriginalPayment() {
        Payment original = Payment.initiate("key-1", PaymentService.hash(request), "GB-ACC-001",
                "GB-ACC-002", new BigDecimal("125.50"), "GBP", NOW);
        when(payments.findByIdempotencyKey("key-1")).thenReturn(Optional.of(original));

        // 125.5 and 125.50 are the same amount, so this is still a replay
        CreatePaymentRequest retry =
                new CreatePaymentRequest("GB-ACC-001", "GB-ACC-002", new BigDecimal("125.5"), "GBP");
        PaymentResult result = service.initiate("key-1", retry);

        assertThat(result.created()).isFalse();
        assertThat(result.payment()).isSameAs(original);
        verify(outbox, never()).save(any());
    }

    @Test
    void sameKeyWithDifferentBodyIsRejected() {
        Payment original = Payment.initiate("key-1", PaymentService.hash(request), "GB-ACC-001",
                "GB-ACC-002", new BigDecimal("125.50"), "GBP", NOW);
        when(payments.findByIdempotencyKey("key-1")).thenReturn(Optional.of(original));

        CreatePaymentRequest different =
                new CreatePaymentRequest("GB-ACC-001", "GB-ACC-002", new BigDecimal("999.00"), "GBP");

        assertThatThrownBy(() -> service.initiate("key-1", different))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void payerAndPayeeMustDiffer() {
        when(payments.findByIdempotencyKey("key-2")).thenReturn(Optional.empty());
        CreatePaymentRequest self =
                new CreatePaymentRequest("GB-ACC-001", "GB-ACC-001", BigDecimal.TEN, "GBP");

        assertThatThrownBy(() -> service.initiate("key-2", self))
                .isInstanceOf(InvalidPaymentException.class);
    }

    @Test
    void approvedLedgerResultCompletesThePaymentOnlyOnce() {
        Payment payment = Payment.initiate("key-1", "hash", "A", "B", BigDecimal.ONE, "GBP", NOW);
        when(payments.findById(payment.getId())).thenReturn(Optional.of(payment));

        service.applyLedgerResult(LedgerResultEvent.approved(payment.getId(), NOW));
        service.applyLedgerResult(LedgerResultEvent.rejected(payment.getId(), "late duplicate", NOW));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(payment.getFailureReason()).isNull();
    }

    @Test
    void rejectedLedgerResultFailsThePayment() {
        Payment payment = Payment.initiate("key-1", "hash", "A", "B", BigDecimal.ONE, "GBP", NOW);
        when(payments.findById(payment.getId())).thenReturn(Optional.of(payment));

        service.applyLedgerResult(LedgerResultEvent.rejected(payment.getId(), "Insufficient funds", NOW));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("Insufficient funds");
    }
}
