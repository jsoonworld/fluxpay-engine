package com.fluxpay.engine.domain.service;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import com.fluxpay.engine.domain.model.webhook.WebhookId;
import com.fluxpay.engine.domain.model.webhook.WebhookStatus;
import com.fluxpay.engine.domain.port.outbound.WebhookRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Domain service for Webhook operations.
 * Handles webhook creation, retrieval, and state updates.
 */
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private final WebhookRepository webhookRepository;

    public WebhookService(WebhookRepository webhookRepository) {
        this.webhookRepository = webhookRepository;
    }

    /**
     * Creates a new webhook with default max retries.
     */
    public Mono<Webhook> createWebhook(String eventType, String payload, String targetUrl) {
        Webhook webhook = Webhook.create(eventType, payload, targetUrl);
        return webhookRepository.save(webhook)
            .doOnSuccess(saved -> log.info("Webhook created: id={}, eventType={}", saved.getId(), saved.getEventType()));
    }

    /**
     * Creates a new webhook with custom max retries.
     */
    public Mono<Webhook> createWebhook(String eventType, String payload, String targetUrl, int maxRetries) {
        Webhook webhook = Webhook.create(eventType, payload, targetUrl, maxRetries);
        return webhookRepository.save(webhook)
            .doOnSuccess(saved -> log.info("Webhook created: id={}, eventType={}, maxRetries={}",
                saved.getId(), saved.getEventType(), maxRetries));
    }

    /**
     * Gets a webhook by its ID.
     */
    public Mono<Webhook> getWebhook(WebhookId id) {
        return webhookRepository.findById(id);
    }

    /**
     * Gets all webhooks with the given status.
     */
    public Flux<Webhook> getWebhooksByStatus(WebhookStatus status) {
        return webhookRepository.findByStatus(status);
    }

    /**
     * Saves an updated webhook.
     */
    public Mono<Webhook> updateWebhook(Webhook webhook) {
        return webhookRepository.save(webhook)
            .doOnSuccess(saved -> log.debug("Webhook updated: id={}, status={}", saved.getId(), saved.getStatus()));
    }
}
