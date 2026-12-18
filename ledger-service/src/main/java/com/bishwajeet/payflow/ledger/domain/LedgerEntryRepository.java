package com.bishwajeet.payflow.ledger.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByPaymentId(UUID paymentId);

    List<LedgerEntry> findByAccountNumberOrderByCreatedAtDesc(String accountNumber);
}
