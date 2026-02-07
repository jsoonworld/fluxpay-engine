package com.fluxpay.engine.infrastructure.persistence.repository;

import com.fluxpay.engine.infrastructure.persistence.entity.WebhookSecretEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for WebhookSecretEntity.
 */
public interface WebhookSecretR2dbcRepository extends ReactiveCrudRepository<WebhookSecretEntity, Long> {

    /**
     * Finds a webhook secret by tenant ID.
     */
    Mono<WebhookSecretEntity> findByTenantId(String tenantId);
}
