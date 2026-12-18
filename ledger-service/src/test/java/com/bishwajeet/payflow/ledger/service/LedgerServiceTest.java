package com.bishwajeet.payflow.ledger.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

import com.bishwajeet.payflow.events.LedgerResultEvent;
import com.bishwajeet.payflow.events.LedgerStatus;
import com.bishwajeet.payflow.events.PaymentRequestedEvent;
import com.bishwajeet.payflow.ledger.domain.AccountRepository;
import com.bishwajeet.payflow.ledger.domain.EntryDirection;
import com.bishwajeet.payflow.ledger.domain.LedgerEntry;
import com.bishwajeet.payflow.ledger.domain.LedgerEntryRepository;

/**
 * Runs against a real database schema (Flyway migrations on H2), including the demo accounts:
 * GB-ACC-001 = 1000 GBP, GB-ACC-002 = 250 GBP, EU-ACC-001 = 500 EUR.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({LedgerService.class, LedgerServiceTest.FixedClock.class})
class LedgerServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private LedgerService ledger;
    @Autowired
    private AccountRepository accounts;
    @Autowired
    private LedgerEntryRepository entries;

    @Test
    void approvedPaymentMovesMoneyAndWritesBalancedEntries() {
        UUID paymentId = UUID.randomUUID();

        LedgerResultEvent result = ledger.process(payment(paymentId, "GB-ACC-001", "GB-ACC-002", "100.00", "GBP"));

        assertThat(result.status()).isEqualTo(LedgerStatus.APPROVED);
        assertThat(accounts.findById("GB-ACC-001").orElseThrow().getBalance()).isEqualByComparingTo("900.00");
        assertThat(accounts.findById("GB-ACC-002").orElseThrow().getBalance()).isEqualByComparingTo("350.00");

        List<LedgerEntry> posted = entries.findByPaymentId(paymentId);
        assertThat(posted).hasSize(2);
        assertThat(posted).extracting(LedgerEntry::getDirection)
                .containsExactlyInAnyOrder(EntryDirection.DEBIT, EntryDirection.CREDIT);
        assertThat(posted).allSatisfy(e -> assertThat(e.getAmount()).isEqualByComparingTo("100.00"));
    }

    @Test
    void insufficientFundsIsRejectedAndBalancesAreUntouched() {
        LedgerResultEvent result = ledger.process(
                payment(UUID.randomUUID(), "GB-ACC-002", "GB-ACC-001", "250.01", "GBP"));

        assertThat(result.status()).isEqualTo(LedgerStatus.REJECTED);
        assertThat(result.reason()).isEqualTo("Insufficient funds");
        assertThat(accounts.findById("GB-ACC-002").orElseThrow().getBalance()).isEqualByComparingTo("250.00");
    }

    @Test
    void redeliveredEventIsNotPostedTwice() {
        UUID paymentId = UUID.randomUUID();
        PaymentRequestedEvent event = payment(paymentId, "GB-ACC-001", "GB-ACC-002", "40.00", "GBP");

        LedgerResultEvent first = ledger.process(event);
        LedgerResultEvent second = ledger.process(event);

        assertThat(second.status()).isEqualTo(first.status());
        assertThat(entries.findByPaymentId(paymentId)).hasSize(2);
        assertThat(accounts.findById("GB-ACC-001").orElseThrow().getBalance()).isEqualByComparingTo("960.00");
    }

    @Test
    void unknownPayerIsRejected() {
        LedgerResultEvent result = ledger.process(
                payment(UUID.randomUUID(), "GB-NOPE-999", "GB-ACC-001", "1.00", "GBP"));

        assertThat(result.status()).isEqualTo(LedgerStatus.REJECTED);
        assertThat(result.reason()).isEqualTo("Payer account not found");
    }

    @Test
    void currencyMismatchIsRejected() {
        LedgerResultEvent result = ledger.process(
                payment(UUID.randomUUID(), "GB-ACC-001", "EU-ACC-001", "10.00", "GBP"));

        assertThat(result.status()).isEqualTo(LedgerStatus.REJECTED);
        assertThat(result.reason()).isEqualTo("Currency mismatch");
    }

    private static PaymentRequestedEvent payment(UUID id, String payer, String payee, String amount, String ccy) {
        return new PaymentRequestedEvent(id, payer, payee, new BigDecimal(amount), ccy, NOW);
    }
}
