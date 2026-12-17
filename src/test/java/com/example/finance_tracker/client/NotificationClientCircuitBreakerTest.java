package com.example.finance_tracker.client;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.example.finance_tracker.event.TransferCompletedEvent;

@SpringBootTest(properties = "notification-service.url=http://127.0.0.1:1")
class NotificationClientCircuitBreakerTest {

    @Autowired
    private NotificationClient notificationClient;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Test
    void fallbackIsUsedAndCircuitOpensAfterFiveFailures() {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker("notificationService");
        circuitBreaker.reset();

        TransferCompletedEvent event = new TransferCompletedEvent(1L, 2L, new BigDecimal("100.00"));
        for (int i = 0; i < 5; i++) {
            notificationClient.sendNotification(event);
        }

        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }
}
