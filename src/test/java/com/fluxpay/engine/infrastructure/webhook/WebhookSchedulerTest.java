package com.fluxpay.engine.infrastructure.webhook;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import com.fluxpay.engine.domain.model.webhook.WebhookStatus;
import com.fluxpay.engine.domain.port.outbound.WebhookRepository;
import com.fluxpay.engine.infrastructure.persistence.entity.WebhookSecretEntity;
import com.fluxpay.engine.infrastructure.persistence.repository.WebhookSecretR2dbcRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebhookSchedulerTest {

    @Mock
    private WebhookRepository webhookRepository;

    @Mock
    private WebhookDeliveryService deliveryService;

    @Mock
    private WebhookSecretR2dbcRepository secretRepository;

    private WebhookScheduler scheduler;

    private static final Duration INITIAL_DELAY = Duration.ofSeconds(1);
    private static final Duration MAX_DELAY = Duration.ofSeconds(16);
    private static final String DEFAULT_TENANT = "__default__";

    @BeforeEach
    void setUp() {
        scheduler = new WebhookScheduler(
            webhookRepository,
            deliveryService,
            secretRepository,
            INITIAL_DELAY,
            MAX_DELAY
        );
    }

    private WebhookSecretEntity createSecretEntity(String tenantId, String secretKey) {
        WebhookSecretEntity entity = new WebhookSecretEntity();
        entity.setTenantId(tenantId);
        entity.setSecretKey(secretKey);
        entity.setCreatedAt(Instant.now());
        return entity;
    }

    @Nested
    @DisplayName("processPendingWebhooks")
    class ProcessPendingTests {

        @Test
        @DisplayName("should deliver PENDING webhook successfully")
        void shouldDeliverPendingWebhook() {
            Webhook webhook = Webhook.create("payment.confirmed", "{}", "https://example.com/webhook");
            WebhookSecretEntity secret = createSecretEntity(DEFAULT_TENANT, "test-secret");

            when(webhookRepository.findByStatus(WebhookStatus.PENDING))
                .thenReturn(Flux.just(webhook));
            when(secretRepository.findByTenantId(DEFAULT_TENANT))
                .thenReturn(Mono.just(secret));
            when(deliveryService.deliver(any(Webhook.class), eq("test-secret")))
                .thenReturn(Mono.just(true));
            when(webhookRepository.save(any(Webhook.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            StepVerifier.create(scheduler.processPendingWebhooks())
                .verifyComplete();

            ArgumentCaptor<Webhook> captor = ArgumentCaptor.forClass(Webhook.class);
            verify(webhookRepository, atLeast(1)).save(captor.capture());

            // The last save should be DELIVERED status
            Webhook lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
            assertThat(lastSaved.getStatus()).isEqualTo(WebhookStatus.DELIVERED);
        }

        @Test
        @DisplayName("should mark webhook as RETRYING on delivery failure with retries remaining")
        void shouldRetryOnDeliveryFailure() {
            Webhook webhook = Webhook.create("payment.confirmed", "{}", "https://example.com/webhook", 3);
            WebhookSecretEntity secret = createSecretEntity(DEFAULT_TENANT, "test-secret");

            when(webhookRepository.findByStatus(WebhookStatus.PENDING))
                .thenReturn(Flux.just(webhook));
            when(secretRepository.findByTenantId(DEFAULT_TENANT))
                .thenReturn(Mono.just(secret));
            when(deliveryService.deliver(any(Webhook.class), anyString()))
                .thenReturn(Mono.just(false));
            when(webhookRepository.save(any(Webhook.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            StepVerifier.create(scheduler.processPendingWebhooks())
                .verifyComplete();

            ArgumentCaptor<Webhook> captor = ArgumentCaptor.forClass(Webhook.class);
            verify(webhookRepository, atLeast(1)).save(captor.capture());

            Webhook lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
            assertThat(lastSaved.getStatus()).isEqualTo(WebhookStatus.RETRYING);
            assertThat(lastSaved.getRetryCount()).isEqualTo(1);
            assertThat(lastSaved.getNextRetryAt()).isNotNull();
        }

        @Test
        @DisplayName("should mark webhook as FAILED when no retries remaining")
        void shouldFailWhenNoRetriesRemaining() {
            // Create webhook with 0 max retries
            Webhook webhook = Webhook.create("payment.confirmed", "{}", "https://example.com/webhook", 0);
            WebhookSecretEntity secret = createSecretEntity(DEFAULT_TENANT, "test-secret");

            when(webhookRepository.findByStatus(WebhookStatus.PENDING))
                .thenReturn(Flux.just(webhook));
            when(secretRepository.findByTenantId(DEFAULT_TENANT))
                .thenReturn(Mono.just(secret));
            when(deliveryService.deliver(any(Webhook.class), anyString()))
                .thenReturn(Mono.just(false));
            when(webhookRepository.save(any(Webhook.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            StepVerifier.create(scheduler.processPendingWebhooks())
                .verifyComplete();

            ArgumentCaptor<Webhook> captor = ArgumentCaptor.forClass(Webhook.class);
            verify(webhookRepository, atLeast(1)).save(captor.capture());

            Webhook lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
            assertThat(lastSaved.getStatus()).isEqualTo(WebhookStatus.FAILED);
        }

        @Test
        @DisplayName("should skip webhook when no secret found for tenant")
        void shouldSkipWhenNoSecret() {
            Webhook webhook = Webhook.create("payment.confirmed", "{}", "https://example.com/webhook");

            when(webhookRepository.findByStatus(WebhookStatus.PENDING))
                .thenReturn(Flux.just(webhook));
            when(secretRepository.findByTenantId(DEFAULT_TENANT))
                .thenReturn(Mono.empty());

            StepVerifier.create(scheduler.processPendingWebhooks())
                .verifyComplete();

            verify(deliveryService, never()).deliver(any(), anyString());
        }
    }

    @Nested
    @DisplayName("processRetryingWebhooks")
    class ProcessRetryingTests {

        @Test
        @DisplayName("should retry webhooks with next_retry_at in the past")
        void shouldRetryReadyWebhooks() {
            Webhook webhook = Webhook.create("payment.confirmed", "{}", "https://example.com/webhook", 3);
            webhook.startSending();
            webhook.recordFailedAttempt("first failure", Instant.now().minusSeconds(10));
            WebhookSecretEntity secret = createSecretEntity(DEFAULT_TENANT, "test-secret");

            when(webhookRepository.findPendingRetries(any(Instant.class)))
                .thenReturn(Flux.just(webhook));
            when(secretRepository.findByTenantId(DEFAULT_TENANT))
                .thenReturn(Mono.just(secret));
            when(deliveryService.deliver(any(Webhook.class), eq("test-secret")))
                .thenReturn(Mono.just(true));
            when(webhookRepository.save(any(Webhook.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            StepVerifier.create(scheduler.processRetryingWebhooks())
                .verifyComplete();

            ArgumentCaptor<Webhook> captor = ArgumentCaptor.forClass(Webhook.class);
            verify(webhookRepository, atLeast(1)).save(captor.capture());

            Webhook lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
            assertThat(lastSaved.getStatus()).isEqualTo(WebhookStatus.DELIVERED);
        }
    }

    @Nested
    @DisplayName("calculateNextRetryDelay")
    class RetryDelayTests {

        @Test
        @DisplayName("should calculate exponential backoff")
        void shouldCalculateExponentialBackoff() {
            // retryCount 0 → 1s, retryCount 1 → 2s, retryCount 2 → 4s, retryCount 3 → 8s
            assertThat(scheduler.calculateNextRetryDelay(0)).isEqualTo(Duration.ofSeconds(1));
            assertThat(scheduler.calculateNextRetryDelay(1)).isEqualTo(Duration.ofSeconds(2));
            assertThat(scheduler.calculateNextRetryDelay(2)).isEqualTo(Duration.ofSeconds(4));
            assertThat(scheduler.calculateNextRetryDelay(3)).isEqualTo(Duration.ofSeconds(8));
        }

        @Test
        @DisplayName("should cap at max delay")
        void shouldCapAtMaxDelay() {
            // retryCount 5 → 32s, but max is 16s
            assertThat(scheduler.calculateNextRetryDelay(5)).isEqualTo(Duration.ofSeconds(16));
        }
    }
}
