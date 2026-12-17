package com.example.finance_tracker.exception;

public class AccountNotFoundException extends RuntimeException {
    public AccountNotFoundException(Long accountId) {
        super("Счет не найден: " + accountId);
    }
}
