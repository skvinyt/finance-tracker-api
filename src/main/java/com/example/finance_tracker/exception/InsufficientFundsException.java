package com.example.finance_tracker.exception;

public class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException(Long accountId) {
        super("Недостаточно средств на счете " + accountId);
    }
}
