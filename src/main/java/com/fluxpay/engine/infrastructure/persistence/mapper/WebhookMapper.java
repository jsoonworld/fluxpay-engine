package com.fluxpay.engine.infrastructure.persistence.mapper;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import com.fluxpay.engine.domain.model.webhook.WebhookId;
import com.fluxpay.engine.domain.model.webhook.WebhookStatus;
import com.fluxpay.engine.infrastructure.persistence.entity.WebhookEntity;
import org.springframework.stereotype.Component;

/**
 * Mapper for converting between Webhook domain objects and persistence entities.
 */
@Component
public class WebhookMapper {

    /**
     * Converts a WebhookEntity to a Webhook domain object.
     *
     * @param entity the WebhookEntity to convert
     * @return the Webhook domain object, or null if entity is null
     */
    public Webhook toDomain(WebhookEntity entity) {
        if (entity == null) {
            return null;
        }

        return Webhook.restore(
            WebhookId.of(entity.getWebhookId()),
            entity.getEventType(),
            entity.getPayload(),
            entity.getTargetUrl(),
            WebhookStatus.valueOf(entity.getStatus()),
            entity.getRetryCount(),
            entity.getMaxRetries(),
            entity.getLastAttemptAt(),
            entity.getNextRetryAt(),
            entity.getErrorMessage(),
            entity.getCreatedAt(),
            entity.getDeliveredAt()
        );
    }

    /**
     * Converts a Webhook domain object to a WebhookEntity.
     *
     * @param webhook  the Webhook domain object to convert
     * @param tenantId the tenant ID to set on the entity
     * @return the WebhookEntity with tenantId set
     * @throws IllegalArgumentException if webhook is null
     */
    public WebhookEntity toEntity(Webhook webhook, String tenantId) {
        if (webhook == null) {
            throw new IllegalArgumentException("Webhook cannot be null");
        }

        WebhookEntity entity = new WebhookEntity();
        entity.setWebhookId(webhook.getId().value());
        entity.setTenantId(tenantId);
        entity.setEventType(webhook.getEventType());
        entity.setPayload(webhook.getPayload());
        entity.setTargetUrl(webhook.getTargetUrl());
        entity.setStatus(webhook.getStatus().name());
        entity.setRetryCount(webhook.getRetryCount());
        entity.setMaxRetries(webhook.getMaxRetries());
        entity.setLastAttemptAt(webhook.getLastAttemptAt());
        entity.setNextRetryAt(webhook.getNextRetryAt());
        entity.setDeliveredAt(webhook.getDeliveredAt());
        entity.setErrorMessage(webhook.getLastError());
        entity.setCreatedAt(webhook.getCreatedAt());

        return entity;
    }
}
