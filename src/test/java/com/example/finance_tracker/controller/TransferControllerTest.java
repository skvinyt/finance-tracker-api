package com.example.finance_tracker.controller;

import com.example.finance_tracker.exception.AccountNotFoundException;
import com.example.finance_tracker.exception.InsufficientFundsException;
import com.example.finance_tracker.exception.InvalidTransferException;
import com.example.finance_tracker.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransferController.class)
class TransferControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransferService transferService;

    @Test
    void transfer_withValidRequest_shouldReturn200() throws Exception {
        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":1000}"))
                .andExpect(status().isOk())
                .andExpect(content().string("Перевод выполнен успешно"));

        verify(transferService).transfer(any());
    }

    @Test
    void transfer_withNullAmount_shouldReturn400() throws Exception {
        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.amount").exists());

        verifyNoInteractions(transferService);
    }

    @Test
    void transfer_withNegativeAmount_shouldReturn400() throws Exception {
        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":-100}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());

        verifyNoInteractions(transferService);
    }

    @Test
    void transfer_withNullAccountId_shouldReturn400() throws Exception {
        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":null,\"toAccountId\":2,\"amount\":1000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.fromAccountId").exists());

        verifyNoInteractions(transferService);
    }

    @Test
    void transfer_withMalformedJson_shouldReturn400() throws Exception {
        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void transfer_whenAccountNotFound_shouldReturn404() throws Exception {
        doThrow(new AccountNotFoundException(1L)).when(transferService).transfer(any());

        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":1000}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Счет не найден: 1"));
    }

    @Test
    void transfer_whenInsufficientFunds_shouldReturn409() throws Exception {
        doThrow(new InsufficientFundsException(1L)).when(transferService).transfer(any());

        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":1000}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Недостаточно средств на счете 1"));
    }

    @Test
    void transfer_whenInvalidTransfer_shouldReturn400() throws Exception {
        doThrow(new InvalidTransferException("Счета должны различаться"))
                .when(transferService).transfer(any());

        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountId\":1,\"amount\":1000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Счета должны различаться"));
    }

    @Test
    void transfer_whenUnexpectedError_shouldReturn500WithoutInternalMessage() throws Exception {
        doThrow(new RuntimeException("db is down")).when(transferService).transfer(any());

        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":1000}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Internal server error"));
    }
}
