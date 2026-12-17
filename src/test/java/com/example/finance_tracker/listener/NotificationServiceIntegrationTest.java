package com.example.finance_tracker.listener;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import com.example.finance_tracker.client.NotificationClient;
import com.example.finance_tracker.event.TransferCompletedEvent;

@SpringBootTest
class NotificationServiceIntegrationTest {

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @MockitoBean
    private NotificationClient notificationClient;

    @Test
    void shouldProcessEventAsynchronously() {
        AtomicReference<String> handlerThread = new AtomicReference<>();
        doAnswer(invocation -> {
            handlerThread.set(Thread.currentThread().getName());
            return null;
        }).when(notificationClient).sendNotification(any(TransferCompletedEvent.class));

        TransferCompletedEvent event = new TransferCompletedEvent(1L, 2L, new BigDecimal("100.00"));
        eventPublisher.publishEvent(event);

        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            verify(notificationClient).sendNotification(event);
            assertThat(handlerThread.get()).startsWith("Async-Notification-");
        });
    }
}
