package com.fluxpay.engine.domain.service;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import com.fluxpay.engine.domain.model.webhook.WebhookId;
import com.fluxpay.engine.domain.model.webhook.WebhookStatus;
import com.fluxpay.engine.domain.port.outbound.WebhookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookServiceTest {

    @Mock
    private WebhookRepository webhookRepository;

    private WebhookService webhookService;

    @BeforeEach
    void setUp() {
        webhookService = new WebhookService(webhookRepository);
    }

    @Nested
    @DisplayName("createWebhook")
    class CreateWebhookTests {

        @Test
        @DisplayName("should create and save webhook in PENDING status")
        void shouldCreateWebhook() {
            when(webhookRepository.save(any(Webhook.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            StepVerifier.create(webhookService.createWebhook("payment.confirmed", "{}", "https://example.com/webhook"))
                .assertNext(webhook -> {
                    assertThat(webhook.getEventType()).isEqualTo("payment.confirmed");
                    assertThat(webhook.getPayload()).isEqualTo("{}");
                    assertThat(webhook.getTargetUrl()).isEqualTo("https://example.com/webhook");
                    assertThat(webhook.getStatus()).isEqualTo(WebhookStatus.PENDING);
                    assertThat(webhook.getRetryCount()).isZero();
                })
                .verifyComplete();
        }

        @Test
        @DisplayName("should create webhook with custom max retries")
        void shouldCreateWebhookWithCustomRetries() {
            when(webhookRepository.save(any(Webhook.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            StepVerifier.create(webhookService.createWebhook("refund.completed", "{}", "https://example.com/webhook", 3))
                .assertNext(webhook -> {
                    assertThat(webhook.getMaxRetries()).isEqualTo(3);
                })
                .verifyComplete();
        }
    }

    @Nested
    @DisplayName("getWebhook")
    class GetWebhookTests {

        @Test
        @DisplayName("should return webhook when found")
        void shouldReturnWebhook() {
            Webhook webhook = Webhook.create("payment.confirmed", "{}", "https://example.com/webhook");
            when(webhookRepository.findById(webhook.getId()))
                .thenReturn(Mono.just(webhook));

            StepVerifier.create(webhookService.getWebhook(webhook.getId()))
                .assertNext(found -> assertThat(found.getId()).isEqualTo(webhook.getId()))
                .verifyComplete();
        }

        @Test
        @DisplayName("should return empty when webhook not found")
        void shouldReturnEmptyWhenNotFound() {
            WebhookId id = WebhookId.generate();
            when(webhookRepository.findById(id))
                .thenReturn(Mono.empty());

            StepVerifier.create(webhookService.getWebhook(id))
                .verifyComplete();
        }
    }

    @Nested
    @DisplayName("getWebhooksByStatus")
    class GetWebhooksByStatusTests {

        @Test
        @DisplayName("should return webhooks with given status")
        void shouldReturnWebhooksByStatus() {
            Webhook wh1 = Webhook.create("event1", "{}", "https://a.com");
            Webhook wh2 = Webhook.create("event2", "{}", "https://b.com");
            when(webhookRepository.findByStatus(WebhookStatus.PENDING))
                .thenReturn(Flux.just(wh1, wh2));

            StepVerifier.create(webhookService.getWebhooksByStatus(WebhookStatus.PENDING))
                .expectNextCount(2)
                .verifyComplete();
        }
    }

    @Nested
    @DisplayName("updateWebhook")
    class UpdateWebhookTests {

        @Test
        @DisplayName("should save updated webhook")
        void shouldSaveUpdatedWebhook() {
            Webhook webhook = Webhook.create("payment.confirmed", "{}", "https://example.com/webhook");
            webhook.startSending();

            when(webhookRepository.save(webhook))
                .thenReturn(Mono.just(webhook));

            StepVerifier.create(webhookService.updateWebhook(webhook))
                .assertNext(saved -> assertThat(saved.getStatus()).isEqualTo(WebhookStatus.SENDING))
                .verifyComplete();
        }
    }
}
