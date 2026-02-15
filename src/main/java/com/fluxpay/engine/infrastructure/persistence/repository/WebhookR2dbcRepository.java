package com.fluxpay.engine.infrastructure.persistence.repository;

import com.fluxpay.engine.infrastructure.persistence.entity.WebhookEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Spring Data R2DBC repository for WebhookEntity.
 */
public interface WebhookR2dbcRepository extends ReactiveCrudRepository<WebhookEntity, Long> {

    /**
     * Finds a webhook by its webhook_id.
     */
    Mono<WebhookEntity> findByWebhookId(String webhookId);

    /**
     * Finds all webhooks with a given status.
     */
    Flux<WebhookEntity> findByStatus(String status);

    /**
     * Finds webhooks in RETRYING status where next_retry_at is at or before the given time.
     */
    @Query("SELECT * FROM webhooks WHERE status = :status AND next_retry_at <= :before")
    Flux<WebhookEntity> findByStatusAndNextRetryAtBefore(String status, Instant before);

    /**
     * Deletes a webhook by its webhook_id.
     */
    Mono<Void> deleteByWebhookId(String webhookId);
}
