package com.bishwajeet.payflow.payment.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.bishwajeet.payflow.payment.domain.Payment;
import com.bishwajeet.payflow.payment.service.IdempotencyConflictException;
import com.bishwajeet.payflow.payment.service.PaymentNotFoundException;
import com.bishwajeet.payflow.payment.service.PaymentResult;
import com.bishwajeet.payflow.payment.service.PaymentService;

@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

    private static final String BODY = """
            {"payerAccount":"GB-ACC-001","payeeAccount":"GB-ACC-002","amount":42.10,"currency":"GBP"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PaymentService paymentService;

    private final Payment payment = Payment.initiate("key-1", "hash", "GB-ACC-001", "GB-ACC-002",
            new BigDecimal("42.10"), "GBP", Instant.parse("2026-01-15T10:00:00Z"));

    @Test
    void createsPaymentAndReturnsLocation() throws Exception {
        when(paymentService.initiate(eq("key-1"), any())).thenReturn(new PaymentResult(payment, true));

        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/payments/" + payment.getId()))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.currency").value("GBP"));
    }

    @Test
    void replayReturnsOk() throws Exception {
        when(paymentService.initiate(eq("key-1"), any())).thenReturn(new PaymentResult(payment, false));

        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(payment.getId().toString()));
    }

    @Test
    void missingIdempotencyKeyIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidBodyIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"payerAccount":"","payeeAccount":"GB-ACC-002","amount":-5,"currency":"pounds"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reusedKeyWithDifferentBodyIsUnprocessable() throws Exception {
        when(paymentService.initiate(eq("key-1"), any())).thenThrow(new IdempotencyConflictException("key-1"));

        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Idempotency key reused"));
    }

    @Test
    void unknownPaymentIsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(paymentService.get(id)).thenThrow(new PaymentNotFoundException(id));

        mvc.perform(get("/api/v1/payments/{id}", id))
                .andExpect(status().isNotFound());
    }
}
