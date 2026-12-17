package com.example.finance_tracker.service;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.example.finance_tracker.dto.TransferRequest;
import com.example.finance_tracker.entity.Account;
import com.example.finance_tracker.entity.Transaction;
import com.example.finance_tracker.event.TransferCompletedEvent;
import com.example.finance_tracker.exception.AccountNotFoundException;
import com.example.finance_tracker.exception.InsufficientFundsException;
import com.example.finance_tracker.exception.InvalidTransferException;
import com.example.finance_tracker.repository.AccountRepository;
import com.example.finance_tracker.repository.TransactionRepository;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TransferService transferService;

    @Test
    void transfer_success() {
        Account from = account(1L, "5000", "RUB");
        Account to = account(2L, "1000", "RUB");
        TransferRequest request = request(1L, 2L, "1000");

        when(accountRepository.findByIdWithLock(1L)).thenReturn(Optional.of(from));
        when(accountRepository.findByIdWithLock(2L)).thenReturn(Optional.of(to));

        transferService.transfer(request);

        assertThat(from.getBalance()).isEqualByComparingTo("4000");
        assertThat(to.getBalance()).isEqualByComparingTo("2000");
        verify(transactionRepository, times(2)).save(any(Transaction.class));
        verify(accountRepository, never()).save(any(Account.class));

        ArgumentCaptor<TransferCompletedEvent> eventCaptor = ArgumentCaptor.forClass(TransferCompletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        TransferCompletedEvent event = eventCaptor.getValue();
        assertThat(event.getFromAccountId()).isEqualTo(1L);
        assertThat(event.getToAccountId()).isEqualTo(2L);
        assertThat(event.getAmount()).isEqualByComparingTo("1000");
    }

    @Test
    void transfer_throwsWhenInsufficientFunds() {
        Account from = account(1L, "500", "RUB");
        Account to = account(2L, "1000", "RUB");
        TransferRequest request = request(1L, 2L, "1000");

        when(accountRepository.findByIdWithLock(1L)).thenReturn(Optional.of(from));
        when(accountRepository.findByIdWithLock(2L)).thenReturn(Optional.of(to));

        assertThatThrownBy(() -> transferService.transfer(request))
                .isInstanceOf(InsufficientFundsException.class)
                .hasMessageContaining("Недостаточно средств");

        verify(transactionRepository, never()).save(any(Transaction.class));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void transfer_throwsWhenAccountNotFound() {
        TransferRequest request = request(1L, 2L, "100");
        when(accountRepository.findByIdWithLock(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.transfer(request))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessageContaining("1");

        verifyNoInteractions(transactionRepository, eventPublisher);
    }

    @Test
    void transfer_throwsForSameAccount() {
        TransferRequest request = request(1L, 1L, "100");

        assertThatThrownBy(() -> transferService.transfer(request))
                .isInstanceOf(InvalidTransferException.class)
                .hasMessageContaining("различаться");

        verifyNoInteractions(accountRepository, transactionRepository, eventPublisher);
    }

    @Test
    void transfer_throwsForCurrencyMismatch() {
        Account from = account(1L, "5000", "RUB");
        Account to = account(2L, "1000", "USD");
        TransferRequest request = request(1L, 2L, "1000");

        when(accountRepository.findByIdWithLock(1L)).thenReturn(Optional.of(from));
        when(accountRepository.findByIdWithLock(2L)).thenReturn(Optional.of(to));

        assertThatThrownBy(() -> transferService.transfer(request))
                .isInstanceOf(InvalidTransferException.class)
                .hasMessageContaining("Валюты");

        verifyNoInteractions(transactionRepository, eventPublisher);
    }

    @Test
    void transfer_throwsWhenAmountIsNull() {
        TransferRequest request = request(1L, 2L, null);

        assertThatThrownBy(() -> transferService.transfer(request))
                .isInstanceOf(InvalidTransferException.class)
                .hasMessageContaining("больше нуля");

        verifyNoInteractions(accountRepository, transactionRepository, eventPublisher);
    }

    @Test
    void transfer_throwsWhenAmountIsNotPositive() {
        TransferRequest request = request(1L, 2L, "0");

        assertThatThrownBy(() -> transferService.transfer(request))
                .isInstanceOf(InvalidTransferException.class);

        verifyNoInteractions(accountRepository, transactionRepository, eventPublisher);
    }

    @Test
    void transfer_throwsWhenAmountHasMoreThanFourDecimalPlaces() {
        TransferRequest request = request(1L, 2L, "1.00001");

        assertThatThrownBy(() -> transferService.transfer(request))
                .isInstanceOf(InvalidTransferException.class)
                .hasMessageContaining("4 знаков");

        verifyNoInteractions(accountRepository, transactionRepository, eventPublisher);
    }

    private Account account(Long id, String balance, String currency) {
        Account account = new Account();
        account.setId(id);
        account.setBalance(new BigDecimal(balance));
        account.setCurrency(currency);
        return account;
    }

    private TransferRequest request(Long fromId, Long toId, String amount) {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(fromId);
        request.setToAccountId(toId);
        request.setAmount(amount == null ? null : new BigDecimal(amount));
        return request;
    }
}
