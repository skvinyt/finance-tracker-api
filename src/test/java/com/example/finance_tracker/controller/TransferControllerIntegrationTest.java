package com.example.finance_tracker.controller;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.transaction.annotation.Transactional;

import com.example.finance_tracker.entity.Account;
import com.example.finance_tracker.entity.User;
import com.example.finance_tracker.repository.AccountRepository;
import com.example.finance_tracker.repository.TransactionRepository;
import com.example.finance_tracker.repository.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Откатывает изменения в БД после каждого теста
class TransferControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void transfer_shouldReturnOkAndChangeBalances() throws Exception {
        User user = new User();
        user.setName("Transfer Test User");
        user.setEmail("transfer-test-" + UUID.randomUUID() + "@example.com");
        userRepository.save(user);

        Account from = createAccount(user, "Main", "50000.00");
        Account to = createAccount(user, "Savings", "150000.00");
        long transactionsBefore = transactionRepository.count();

        String jsonBody = """
                {
                  "fromAccountId": %d,
                  "toAccountId": %d,
                  "amount": 1000.00
                }
                """.formatted(from.getId(), to.getId());

        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isOk())
                .andExpect(content().string("Перевод выполнен успешно"));

        Account updatedFrom = accountRepository.findById(from.getId()).orElseThrow();
        Account updatedTo = accountRepository.findById(to.getId()).orElseThrow();

        assertThat(updatedFrom.getBalance()).isEqualByComparingTo("49000.00");
        assertThat(updatedTo.getBalance()).isEqualByComparingTo("151000.00");
        assertThat(transactionRepository.count()).isEqualTo(transactionsBefore + 2);
    }

    private Account createAccount(User user, String name, String balance) {
        Account account = new Account();
        account.setUser(user);
        account.setName(name);
        account.setCurrency("RUB");
        account.setBalance(new BigDecimal(balance));
        return accountRepository.save(account);
    }
}
