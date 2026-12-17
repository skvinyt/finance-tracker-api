package com.example.finance_tracker.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.finance_tracker.dto.TransferRequest;
import com.example.finance_tracker.entity.Account;
import com.example.finance_tracker.entity.Transaction;
import com.example.finance_tracker.entity.TransactionType;
import com.example.finance_tracker.event.TransferCompletedEvent;
import com.example.finance_tracker.exception.AccountNotFoundException;
import com.example.finance_tracker.exception.InsufficientFundsException;
import com.example.finance_tracker.exception.InvalidTransferException;
import com.example.finance_tracker.repository.AccountRepository;
import com.example.finance_tracker.repository.TransactionRepository;

@Service
public class TransferService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           ApplicationEventPublisher eventPublisher) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void transfer(TransferRequest request) {
        validateRequest(request);

        // Защита от deadlock: блокируем счета в порядке возрастания ID
        Long firstId = Math.min(request.getFromAccountId(), request.getToAccountId());
        Long secondId = Math.max(request.getFromAccountId(), request.getToAccountId());

        Account firstLocked = accountRepository.findByIdWithLock(firstId)
                .orElseThrow(() -> new AccountNotFoundException(firstId));
        Account secondLocked = accountRepository.findByIdWithLock(secondId)
                .orElseThrow(() -> new AccountNotFoundException(secondId));

        Account fromAccount = firstLocked.getId().equals(request.getFromAccountId()) ? firstLocked : secondLocked;
        Account toAccount = firstLocked.getId().equals(request.getToAccountId()) ? firstLocked : secondLocked;

        if (!fromAccount.getCurrency().equals(toAccount.getCurrency())) {
            throw new InvalidTransferException("Валюты счетов должны совпадать");
        }

        if (fromAccount.getBalance().compareTo(request.getAmount()) < 0) {
            throw new InsufficientFundsException(fromAccount.getId());
        }

        // Сущности управляемые: изменения будут записаны при flush/commit
        fromAccount.setBalance(fromAccount.getBalance().subtract(request.getAmount()));
        toAccount.setBalance(toAccount.getBalance().add(request.getAmount()));

        Transaction expense = new Transaction();
        expense.setAccount(fromAccount);
        expense.setAmount(request.getAmount());
        expense.setType(TransactionType.EXPENSE);
        expense.setCategory("Transfer");
        expense.setDescription("Перевод на счет " + toAccount.getId());
        expense.setCreatedAt(OffsetDateTime.now());
        transactionRepository.save(expense);

        Transaction income = new Transaction();
        income.setAccount(toAccount);
        income.setAmount(request.getAmount());
        income.setType(TransactionType.INCOME);
        income.setCategory("Transfer");
        income.setDescription("Перевод со счета " + fromAccount.getId());
        income.setCreatedAt(OffsetDateTime.now());
        transactionRepository.save(income);

        // Слушатель с AFTER_COMMIT отправит уведомление только после успешного коммита
        eventPublisher.publishEvent(new TransferCompletedEvent(
                fromAccount.getId(),
                toAccount.getId(),
                request.getAmount()
        ));
    }

    private void validateRequest(TransferRequest request) {
        if (request == null) {
            throw new InvalidTransferException("Запрос на перевод обязателен");
        }
        if (request.getFromAccountId() == null || request.getToAccountId() == null) {
            throw new InvalidTransferException("Идентификаторы счетов обязательны");
        }
        if (request.getAmount() == null || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransferException("Сумма перевода должна быть больше нуля");
        }
        if (request.getFromAccountId().equals(request.getToAccountId())) {
            throw new InvalidTransferException("Счета должны различаться");
        }
        if (request.getAmount().stripTrailingZeros().scale() > 4) {
            throw new InvalidTransferException("Сумма должна иметь не более 4 знаков после запятой");
        }
    }
}
