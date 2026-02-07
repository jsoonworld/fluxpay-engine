package com.fluxpay.engine.infrastructure.webhook;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import com.fluxpay.engine.domain.model.webhook.WebhookStatus;
import com.fluxpay.engine.domain.port.outbound.WebhookRepository;
import com.fluxpay.engine.infrastructure.persistence.repository.WebhookSecretR2dbcRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;

/**
 * Scheduler for processing pending and retrying webhooks.
 * Handles delivery, retry logic with exponential backoff, and failure management.
 */
public class WebhookScheduler {

    private static final Logger log = LoggerFactory.getLogger(WebhookScheduler.class);
    private static final String DEFAULT_TENANT = "__default__";

    private final WebhookRepository webhookRepository;
    private final WebhookDeliveryService deliveryService;
    private final WebhookSecretR2dbcRepository secretRepository;
    private final Duration initialDelay;
    private final Duration maxDelay;

    public WebhookScheduler(WebhookRepository webhookRepository,
                             WebhookDeliveryService deliveryService,
                             WebhookSecretR2dbcRepository secretRepository,
                             Duration initialDelay,
                             Duration maxDelay) {
        this.webhookRepository = webhookRepository;
        this.deliveryService = deliveryService;
        this.secretRepository = secretRepository;
        this.initialDelay = initialDelay;
        this.maxDelay = maxDelay;
    }

    /**
     * Processes all webhooks in PENDING status.
     * For each webhook, looks up the tenant secret, delivers, and updates status.
     */
    public Mono<Void> processPendingWebhooks() {
        return webhookRepository.findByStatus(WebhookStatus.PENDING)
            .flatMap(this::processWebhook)
            .then();
    }

    /**
     * Processes all webhooks in RETRYING status whose next_retry_at is in the past.
     */
    public Mono<Void> processRetryingWebhooks() {
        return webhookRepository.findPendingRetries(Instant.now())
            .flatMap(this::processWebhook)
            .then();
    }

    private Mono<Webhook> processWebhook(Webhook webhook) {
        return secretRepository.findByTenantId(DEFAULT_TENANT)
            .flatMap(secret -> {
                webhook.startSending();
                return webhookRepository.save(webhook)
                    .then(deliveryService.deliver(webhook, secret.getSecretKey()))
                    .flatMap(success -> {
                        if (success) {
                            webhook.markDelivered();
                        } else {
                            if (webhook.canRetry()) {
                                Duration delay = calculateNextRetryDelay(webhook.getRetryCount());
                                webhook.recordFailedAttempt("Delivery failed", Instant.now().plus(delay));
                            } else {
                                webhook.markFailed("Delivery failed after max retries");
                            }
                        }
                        return webhookRepository.save(webhook);
                    });
            });
    }

    /**
     * Calculates the next retry delay using exponential backoff.
     * Formula: min(initialDelay * 2^retryCount, maxDelay)
     *
     * @param retryCount the current retry count (0-based)
     * @return the duration to wait before the next retry
     */
    public Duration calculateNextRetryDelay(int retryCount) {
        long delaySeconds = initialDelay.toSeconds() * (1L << retryCount);
        long maxSeconds = maxDelay.toSeconds();
        return Duration.ofSeconds(Math.min(delaySeconds, maxSeconds));
    }
}
