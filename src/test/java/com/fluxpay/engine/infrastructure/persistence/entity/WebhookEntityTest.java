package com.fluxpay.engine.infrastructure.persistence.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for WebhookEntity.
 * Following TDD: RED -> GREEN -> REFACTOR
 */
@DisplayName("WebhookEntity")
class WebhookEntityTest {

    @Test
    @DisplayName("should create entity with default constructor")
    void shouldCreateEntityWithDefaultConstructor() {
        WebhookEntity entity = new WebhookEntity();

        assertThat(entity).isNotNull();
        assertThat(entity.getId()).isNull();
        assertThat(entity.getWebhookId()).isNull();
        assertThat(entity.getTenantId()).isNull();
        assertThat(entity.getEventType()).isNull();
        assertThat(entity.getPayload()).isNull();
        assertThat(entity.getTargetUrl()).isNull();
        assertThat(entity.getStatus()).isNull();
        assertThat(entity.getRetryCount()).isEqualTo(0);
        assertThat(entity.getMaxRetries()).isEqualTo(0);
        assertThat(entity.getLastAttemptAt()).isNull();
        assertThat(entity.getNextRetryAt()).isNull();
        assertThat(entity.getDeliveredAt()).isNull();
        assertThat(entity.getErrorMessage()).isNull();
        assertThat(entity.getCreatedAt()).isNull();
    }

    @Test
    @DisplayName("should create entity with all-args constructor and set all fields")
    void shouldCreateEntityWithAllArgsConstructor() {
        Long id = 1L;
        String webhookId = "whk_abc123";
        String tenantId = "tenant_1";
        String eventType = "payment.confirmed";
        String payload = "{\"id\":\"pay_123\"}";
        String targetUrl = "https://example.com/webhook";
        String status = "PENDING";
        int retryCount = 2;
        int maxRetries = 5;
        Instant lastAttemptAt = Instant.parse("2026-02-01T10:00:00Z");
        Instant nextRetryAt = Instant.parse("2026-02-01T10:05:00Z");
        Instant deliveredAt = null;
        String errorMessage = "Connection timeout";
        Instant createdAt = Instant.parse("2026-02-01T09:00:00Z");

        WebhookEntity entity = new WebhookEntity(
            id, webhookId, tenantId, eventType, payload, targetUrl,
            status, retryCount, maxRetries, lastAttemptAt, nextRetryAt,
            deliveredAt, errorMessage, createdAt
        );

        assertThat(entity.getId()).isEqualTo(id);
        assertThat(entity.getWebhookId()).isEqualTo(webhookId);
        assertThat(entity.getTenantId()).isEqualTo(tenantId);
        assertThat(entity.getEventType()).isEqualTo(eventType);
        assertThat(entity.getPayload()).isEqualTo(payload);
        assertThat(entity.getTargetUrl()).isEqualTo(targetUrl);
        assertThat(entity.getStatus()).isEqualTo(status);
        assertThat(entity.getRetryCount()).isEqualTo(retryCount);
        assertThat(entity.getMaxRetries()).isEqualTo(maxRetries);
        assertThat(entity.getLastAttemptAt()).isEqualTo(lastAttemptAt);
        assertThat(entity.getNextRetryAt()).isEqualTo(nextRetryAt);
        assertThat(entity.getDeliveredAt()).isNull();
        assertThat(entity.getErrorMessage()).isEqualTo(errorMessage);
        assertThat(entity.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("should set and get all fields via setters")
    void shouldSetAndGetAllFieldsViaSetters() {
        WebhookEntity entity = new WebhookEntity();

        Long id = 42L;
        String webhookId = "whk_setter_test";
        String tenantId = "tenant_2";
        String eventType = "refund.completed";
        String payload = "{\"refundId\":\"ref_456\"}";
        String targetUrl = "https://api.example.com/hooks";
        String status = "DELIVERED";
        int retryCount = 3;
        int maxRetries = 10;
        Instant lastAttemptAt = Instant.parse("2026-02-02T12:00:00Z");
        Instant nextRetryAt = Instant.parse("2026-02-02T12:10:00Z");
        Instant deliveredAt = Instant.parse("2026-02-02T12:00:01Z");
        String errorMessage = "HTTP 500";
        Instant createdAt = Instant.parse("2026-02-02T11:00:00Z");

        entity.setId(id);
        entity.setWebhookId(webhookId);
        entity.setTenantId(tenantId);
        entity.setEventType(eventType);
        entity.setPayload(payload);
        entity.setTargetUrl(targetUrl);
        entity.setStatus(status);
        entity.setRetryCount(retryCount);
        entity.setMaxRetries(maxRetries);
        entity.setLastAttemptAt(lastAttemptAt);
        entity.setNextRetryAt(nextRetryAt);
        entity.setDeliveredAt(deliveredAt);
        entity.setErrorMessage(errorMessage);
        entity.setCreatedAt(createdAt);

        assertThat(entity.getId()).isEqualTo(id);
        assertThat(entity.getWebhookId()).isEqualTo(webhookId);
        assertThat(entity.getTenantId()).isEqualTo(tenantId);
        assertThat(entity.getEventType()).isEqualTo(eventType);
        assertThat(entity.getPayload()).isEqualTo(payload);
        assertThat(entity.getTargetUrl()).isEqualTo(targetUrl);
        assertThat(entity.getStatus()).isEqualTo(status);
        assertThat(entity.getRetryCount()).isEqualTo(retryCount);
        assertThat(entity.getMaxRetries()).isEqualTo(maxRetries);
        assertThat(entity.getLastAttemptAt()).isEqualTo(lastAttemptAt);
        assertThat(entity.getNextRetryAt()).isEqualTo(nextRetryAt);
        assertThat(entity.getDeliveredAt()).isEqualTo(deliveredAt);
        assertThat(entity.getErrorMessage()).isEqualTo(errorMessage);
        assertThat(entity.getCreatedAt()).isEqualTo(createdAt);
    }
}
