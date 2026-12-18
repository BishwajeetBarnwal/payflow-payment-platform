package com.bishwajeet.payflow.ledger.service;

public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(String accountNumber) {
        super("No account " + accountNumber);
    }
}
