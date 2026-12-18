package com.bishwajeet.payflow.ledger.domain;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedPaymentRepository extends JpaRepository<ProcessedPayment, UUID> {
}
