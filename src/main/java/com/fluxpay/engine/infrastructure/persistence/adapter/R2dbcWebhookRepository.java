package com.fluxpay.engine.infrastructure.persistence.adapter;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import com.fluxpay.engine.domain.model.webhook.WebhookId;
import com.fluxpay.engine.domain.model.webhook.WebhookStatus;
import com.fluxpay.engine.domain.port.outbound.WebhookRepository;
import com.fluxpay.engine.infrastructure.persistence.entity.WebhookEntity;
import com.fluxpay.engine.infrastructure.persistence.mapper.WebhookMapper;
import com.fluxpay.engine.infrastructure.persistence.repository.WebhookR2dbcRepository;
import com.fluxpay.engine.infrastructure.tenant.TenantContext;
import com.fluxpay.engine.infrastructure.tenant.TenantNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * R2DBC implementation of WebhookRepository.
 * Adapts the domain repository interface to Spring Data R2DBC.
 */
@Repository
public class R2dbcWebhookRepository implements WebhookRepository {

    private static final Logger log = LoggerFactory.getLogger(R2dbcWebhookRepository.class);

    private final WebhookR2dbcRepository r2dbcRepository;
    private final WebhookMapper mapper;

    public R2dbcWebhookRepository(WebhookR2dbcRepository r2dbcRepository, WebhookMapper mapper) {
        this.r2dbcRepository = r2dbcRepository;
        this.mapper = mapper;
    }

    @Override
    public Mono<Webhook> save(Webhook webhook) {
        log.debug("Saving webhook: id={}", webhook.getId());

        return TenantContext.getTenantIdOrEmpty()
            .switchIfEmpty(Mono.error(new TenantNotFoundException("Tenant ID is required for saving webhooks")))
            .flatMap(tenantId -> {
                WebhookEntity entity = mapper.toEntity(webhook, tenantId);
                return r2dbcRepository.save(entity);
            })
            .map(mapper::toDomain)
            .doOnSuccess(saved -> log.debug("Webhook saved: id={}", saved.getId()))
            .doOnError(error -> log.error("Failed to save webhook: id={}", webhook.getId(), error));
    }

    @Override
    public Mono<Webhook> findById(WebhookId id) {
        log.debug("Finding webhook by id: {}", id);

        return r2dbcRepository.findByWebhookId(id.value())
            .map(mapper::toDomain)
            .doOnSuccess(webhook -> {
                if (webhook != null) {
                    log.debug("Webhook found: id={}", id);
                } else {
                    log.debug("Webhook not found: id={}", id);
                }
            })
            .doOnError(error -> log.error("Failed to find webhook by id: {}", id, error));
    }

    @Override
    public Flux<Webhook> findByStatus(WebhookStatus status) {
        log.debug("Finding webhooks by status: {}", status);

        return r2dbcRepository.findByStatus(status.name())
            .map(mapper::toDomain)
            .doOnComplete(() -> log.debug("Completed finding webhooks for status: {}", status))
            .doOnError(error -> log.error("Failed to find webhooks by status: {}", status, error));
    }

    @Override
    public Flux<Webhook> findPendingRetries(Instant before) {
        log.debug("Finding pending retries before: {}", before);

        return r2dbcRepository.findByStatusAndNextRetryAtBefore(WebhookStatus.RETRYING.name(), before)
            .map(mapper::toDomain)
            .doOnComplete(() -> log.debug("Completed finding pending retries before: {}", before))
            .doOnError(error -> log.error("Failed to find pending retries before: {}", before, error));
    }

    @Override
    public Mono<Void> delete(WebhookId id) {
        log.debug("Deleting webhook: id={}", id);

        return r2dbcRepository.deleteByWebhookId(id.value())
            .doOnSuccess(v -> log.debug("Webhook deleted: id={}", id))
            .doOnError(error -> log.error("Failed to delete webhook: id={}", id, error));
    }
}
