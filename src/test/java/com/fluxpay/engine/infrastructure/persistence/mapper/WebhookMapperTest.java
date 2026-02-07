package com.fluxpay.engine.infrastructure.persistence.mapper;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import com.fluxpay.engine.domain.model.webhook.WebhookId;
import com.fluxpay.engine.domain.model.webhook.WebhookStatus;
import com.fluxpay.engine.infrastructure.persistence.entity.WebhookEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for WebhookMapper.
 * Following TDD: RED -> GREEN -> REFACTOR
 */
@DisplayName("WebhookMapper")
class WebhookMapperTest {

    private WebhookMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new WebhookMapper();
    }

    @Test
    @DisplayName("should convert WebhookEntity to Webhook domain object")
    void shouldConvertEntityToDomain() {
        String webhookId = "whk_abc123";
        String eventType = "payment.confirmed";
        String payload = "{\"paymentId\":\"pay_123\",\"amount\":10000}";
        String targetUrl = "https://example.com/webhook";
        String status = "RETRYING";
        int retryCount = 2;
        int maxRetries = 5;
        Instant lastAttemptAt = Instant.parse("2026-02-01T10:00:00Z");
        Instant nextRetryAt = Instant.parse("2026-02-01T10:05:00Z");
        String errorMessage = "Connection timeout";
        Instant createdAt = Instant.parse("2026-02-01T09:00:00Z");
        Instant deliveredAt = null;

        WebhookEntity entity = new WebhookEntity(
            1L, webhookId, "tenant_1", eventType, payload, targetUrl,
            status, retryCount, maxRetries, lastAttemptAt, nextRetryAt,
            deliveredAt, errorMessage, createdAt
        );

        Webhook webhook = mapper.toDomain(entity);

        assertThat(webhook).isNotNull();
        assertThat(webhook.getId().value()).isEqualTo(webhookId);
        assertThat(webhook.getEventType()).isEqualTo(eventType);
        assertThat(webhook.getPayload()).isEqualTo(payload);
        assertThat(webhook.getTargetUrl()).isEqualTo(targetUrl);
        assertThat(webhook.getStatus()).isEqualTo(WebhookStatus.RETRYING);
        assertThat(webhook.getRetryCount()).isEqualTo(retryCount);
        assertThat(webhook.getMaxRetries()).isEqualTo(maxRetries);
        assertThat(webhook.getLastAttemptAt()).isEqualTo(lastAttemptAt);
        assertThat(webhook.getNextRetryAt()).isEqualTo(nextRetryAt);
        assertThat(webhook.getLastError()).isEqualTo(errorMessage);
        assertThat(webhook.getCreatedAt()).isEqualTo(createdAt);
        assertThat(webhook.getDeliveredAt()).isNull();
    }

    @Test
    @DisplayName("should convert delivered WebhookEntity to domain with deliveredAt")
    void shouldConvertDeliveredEntityToDomain() {
        Instant deliveredAt = Instant.parse("2026-02-01T10:00:01Z");
        Instant createdAt = Instant.parse("2026-02-01T09:00:00Z");
        Instant lastAttemptAt = deliveredAt;

        WebhookEntity entity = new WebhookEntity(
            2L, "whk_delivered123", "tenant_1", "payment.confirmed",
            "{\"id\":\"pay_456\"}", "https://example.com/hook",
            "DELIVERED", 0, 5, lastAttemptAt, null,
            deliveredAt, null, createdAt
        );

        Webhook webhook = mapper.toDomain(entity);

        assertThat(webhook.getStatus()).isEqualTo(WebhookStatus.DELIVERED);
        assertThat(webhook.getDeliveredAt()).isEqualTo(deliveredAt);
        assertThat(webhook.getLastError()).isNull();
    }

    @Test
    @DisplayName("should return null when entity is null")
    void shouldReturnNullWhenEntityIsNull() {
        Webhook result = mapper.toDomain(null);
        assertThat(result).isNull();
    }

    @Test
    @DisplayName("should convert Webhook domain object to WebhookEntity")
    void shouldConvertDomainToEntity() {
        String tenantId = "tenant_1";
        Webhook webhook = Webhook.create("payment.confirmed", "{\"id\":\"pay_123\"}", "https://example.com/webhook");

        WebhookEntity entity = mapper.toEntity(webhook, tenantId);

        assertThat(entity).isNotNull();
        assertThat(entity.getWebhookId()).isEqualTo(webhook.getId().value());
        assertThat(entity.getTenantId()).isEqualTo(tenantId);
        assertThat(entity.getEventType()).isEqualTo("payment.confirmed");
        assertThat(entity.getPayload()).isEqualTo("{\"id\":\"pay_123\"}");
        assertThat(entity.getTargetUrl()).isEqualTo("https://example.com/webhook");
        assertThat(entity.getStatus()).isEqualTo("PENDING");
        assertThat(entity.getRetryCount()).isEqualTo(0);
        assertThat(entity.getMaxRetries()).isEqualTo(5);
        assertThat(entity.getLastAttemptAt()).isNull();
        assertThat(entity.getNextRetryAt()).isNull();
        assertThat(entity.getDeliveredAt()).isNull();
        assertThat(entity.getErrorMessage()).isNull();
        assertThat(entity.getCreatedAt()).isEqualTo(webhook.getCreatedAt());
    }

    @Test
    @DisplayName("should convert Webhook with retry state to entity")
    void shouldConvertWebhookWithRetryStateToEntity() {
        String tenantId = "tenant_2";
        Webhook webhook = Webhook.create("refund.completed", "{\"id\":\"ref_789\"}", "https://api.example.com/hooks");
        webhook.startSending();
        Instant nextRetry = Instant.now().plusSeconds(60);
        webhook.recordFailedAttempt("HTTP 500 Internal Server Error", nextRetry);

        WebhookEntity entity = mapper.toEntity(webhook, tenantId);

        assertThat(entity.getStatus()).isEqualTo("RETRYING");
        assertThat(entity.getRetryCount()).isEqualTo(1);
        assertThat(entity.getMaxRetries()).isEqualTo(5);
        assertThat(entity.getLastAttemptAt()).isNotNull();
        assertThat(entity.getNextRetryAt()).isEqualTo(nextRetry);
        assertThat(entity.getErrorMessage()).isEqualTo("HTTP 500 Internal Server Error");
        assertThat(entity.getDeliveredAt()).isNull();
    }

    @Test
    @DisplayName("should throw IllegalArgumentException when webhook is null")
    void shouldThrowWhenWebhookIsNull() {
        assertThatThrownBy(() -> mapper.toEntity(null, "tenant_1"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Webhook cannot be null");
    }

    @Test
    @DisplayName("should roundtrip entity -> domain -> entity preserving all fields")
    void shouldRoundtripPreservingAllFields() {
        String tenantId = "tenant_roundtrip";
        Instant createdAt = Instant.parse("2026-02-01T09:00:00Z");
        Instant lastAttemptAt = Instant.parse("2026-02-01T10:00:00Z");
        Instant nextRetryAt = Instant.parse("2026-02-01T10:05:00Z");

        WebhookEntity original = new WebhookEntity(
            1L, "whk_roundtrip", tenantId, "payment.confirmed",
            "{\"amount\":5000}", "https://example.com/hook",
            "RETRYING", 3, 5, lastAttemptAt, nextRetryAt,
            null, "Timeout", createdAt
        );

        Webhook domain = mapper.toDomain(original);
        WebhookEntity roundtripped = mapper.toEntity(domain, tenantId);

        // id (database PK) is not set since it's generated by DB
        assertThat(roundtripped.getId()).isNull();
        assertThat(roundtripped.getWebhookId()).isEqualTo(original.getWebhookId());
        assertThat(roundtripped.getTenantId()).isEqualTo(original.getTenantId());
        assertThat(roundtripped.getEventType()).isEqualTo(original.getEventType());
        assertThat(roundtripped.getPayload()).isEqualTo(original.getPayload());
        assertThat(roundtripped.getTargetUrl()).isEqualTo(original.getTargetUrl());
        assertThat(roundtripped.getStatus()).isEqualTo(original.getStatus());
        assertThat(roundtripped.getRetryCount()).isEqualTo(original.getRetryCount());
        assertThat(roundtripped.getMaxRetries()).isEqualTo(original.getMaxRetries());
        assertThat(roundtripped.getLastAttemptAt()).isEqualTo(original.getLastAttemptAt());
        assertThat(roundtripped.getNextRetryAt()).isEqualTo(original.getNextRetryAt());
        assertThat(roundtripped.getErrorMessage()).isEqualTo(original.getErrorMessage());
        assertThat(roundtripped.getCreatedAt()).isEqualTo(original.getCreatedAt());
    }
}
