package com.bishwajeet.payflow.ledger.service;

public class AccountAlreadyExistsException extends RuntimeException {

    public AccountAlreadyExistsException(String accountNumber) {
        super("Account " + accountNumber + " already exists");
    }
}
