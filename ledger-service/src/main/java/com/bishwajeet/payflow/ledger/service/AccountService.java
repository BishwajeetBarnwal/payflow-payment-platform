package com.bishwajeet.payflow.ledger.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bishwajeet.payflow.ledger.domain.Account;
import com.bishwajeet.payflow.ledger.domain.AccountRepository;
import com.bishwajeet.payflow.ledger.domain.LedgerEntry;
import com.bishwajeet.payflow.ledger.domain.LedgerEntryRepository;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final LedgerEntryRepository entries;
    private final Clock clock;

    public AccountService(AccountRepository accounts, LedgerEntryRepository entries, Clock clock) {
        this.accounts = accounts;
        this.entries = entries;
        this.clock = clock;
    }

    @Transactional
    public Account open(String accountNumber, String ownerName, String currency, BigDecimal openingBalance) {
        if (accounts.existsById(accountNumber)) {
            throw new AccountAlreadyExistsException(accountNumber);
        }
        return accounts.save(new Account(accountNumber, ownerName, currency, openingBalance, clock.instant()));
    }

    @Transactional(readOnly = true)
    public Account get(String accountNumber) {
        return accounts.findById(accountNumber).orElseThrow(() -> new AccountNotFoundException(accountNumber));
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> statement(String accountNumber) {
        get(accountNumber);
        return entries.findByAccountNumberOrderByCreatedAtDesc(accountNumber);
    }
}
