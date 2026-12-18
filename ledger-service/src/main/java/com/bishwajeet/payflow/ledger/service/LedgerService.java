package com.bishwajeet.payflow.ledger.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bishwajeet.payflow.events.LedgerResultEvent;
import com.bishwajeet.payflow.events.PaymentRequestedEvent;
import com.bishwajeet.payflow.ledger.domain.Account;
import com.bishwajeet.payflow.ledger.domain.AccountRepository;
import com.bishwajeet.payflow.ledger.domain.EntryDirection;
import com.bishwajeet.payflow.ledger.domain.LedgerEntry;
import com.bishwajeet.payflow.ledger.domain.LedgerEntryRepository;
import com.bishwajeet.payflow.ledger.domain.ProcessedPayment;
import com.bishwajeet.payflow.ledger.domain.ProcessedPaymentRepository;

@Service
public class LedgerService {

    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);

    private final AccountRepository accounts;
    private final LedgerEntryRepository entries;
    private final ProcessedPaymentRepository processed;
    private final Clock clock;

    public LedgerService(AccountRepository accounts, LedgerEntryRepository entries,
                         ProcessedPaymentRepository processed, Clock clock) {
        this.accounts = accounts;
        this.entries = entries;
        this.processed = processed;
        this.clock = clock;
    }

    /**
     * Posts a payment as a balanced debit/credit pair, or rejects it.
     * Calling this again for the same payment id returns the stored outcome without posting twice.
     */
    @Transactional
    public LedgerResultEvent process(PaymentRequestedEvent event) {
        Optional<ProcessedPayment> previous = processed.findById(event.paymentId());
        if (previous.isPresent()) {
            log.info("Payment {} already processed, replaying outcome {}", event.paymentId(),
                    previous.get().getStatus());
            return toEvent(previous.get());
        }

        Instant now = clock.instant();
        LedgerResultEvent result = post(event, now);
        processed.save(new ProcessedPayment(event.paymentId(), result.status(), result.reason(), now));
        log.info("Payment {} {}{}", event.paymentId(), result.status(),
                result.reason() == null ? "" : " (" + result.reason() + ")");
        return result;
    }

    private LedgerResultEvent post(PaymentRequestedEvent event, Instant now) {
        // Lock both accounts in a fixed order so that A->B and B->A at the same time cannot deadlock.
        List<String> lockOrder = Stream.of(event.payerAccount(), event.payeeAccount()).sorted().toList();
        Map<String, Account> locked = new HashMap<>();
        for (String accountNumber : lockOrder) {
            accounts.findForUpdate(accountNumber).ifPresent(a -> locked.put(accountNumber, a));
        }

        Account payer = locked.get(event.payerAccount());
        Account payee = locked.get(event.payeeAccount());
        BigDecimal amount = event.amount();

        if (payer == null) {
            return LedgerResultEvent.rejected(event.paymentId(), "Payer account not found", now);
        }
        if (payee == null) {
            return LedgerResultEvent.rejected(event.paymentId(), "Payee account not found", now);
        }
        if (!payer.getCurrency().equals(event.currency()) || !payee.getCurrency().equals(event.currency())) {
            return LedgerResultEvent.rejected(event.paymentId(), "Currency mismatch", now);
        }
        if (!payer.canDebit(amount)) {
            return LedgerResultEvent.rejected(event.paymentId(), "Insufficient funds", now);
        }

        payer.debit(amount);
        payee.credit(amount);
        entries.save(new LedgerEntry(event.paymentId(), payer.getAccountNumber(), EntryDirection.DEBIT,
                amount, event.currency(), now));
        entries.save(new LedgerEntry(event.paymentId(), payee.getAccountNumber(), EntryDirection.CREDIT,
                amount, event.currency(), now));
        return LedgerResultEvent.approved(event.paymentId(), now);
    }

    private static LedgerResultEvent toEvent(ProcessedPayment p) {
        return new LedgerResultEvent(p.getPaymentId(), p.getStatus(), p.getReason(), p.getProcessedAt());
    }
}
