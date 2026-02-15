package com.fluxpay.engine.infrastructure.persistence.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;

/**
 * R2DBC entity for webhooks table.
 */
@Table("webhooks")
public class WebhookEntity {

    @Id
    private Long id;

    @Column("webhook_id")
    private String webhookId;

    @Column("tenant_id")
    private String tenantId;

    @Column("event_type")
    private String eventType;

    @Column("payload")
    private String payload;

    @Column("target_url")
    private String targetUrl;

    @Column("status")
    private String status;

    @Column("retry_count")
    private int retryCount;

    @Column("max_retries")
    private int maxRetries;

    @Column("last_attempt_at")
    private Instant lastAttemptAt;

    @Column("next_retry_at")
    private Instant nextRetryAt;

    @Column("delivered_at")
    private Instant deliveredAt;

    @Column("error_message")
    private String errorMessage;

    @Column("created_at")
    private Instant createdAt;

    // Default constructor for R2DBC
    public WebhookEntity() {
    }

    // All-args constructor
    public WebhookEntity(Long id, String webhookId, String tenantId, String eventType,
                         String payload, String targetUrl, String status, int retryCount,
                         int maxRetries, Instant lastAttemptAt, Instant nextRetryAt,
                         Instant deliveredAt, String errorMessage, Instant createdAt) {
        this.id = id;
        this.webhookId = webhookId;
        this.tenantId = tenantId;
        this.eventType = eventType;
        this.payload = payload;
        this.targetUrl = targetUrl;
        this.status = status;
        this.retryCount = retryCount;
        this.maxRetries = maxRetries;
        this.lastAttemptAt = lastAttemptAt;
        this.nextRetryAt = nextRetryAt;
        this.deliveredAt = deliveredAt;
        this.errorMessage = errorMessage;
        this.createdAt = createdAt;
    }

    // Getters and setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getWebhookId() {
        return webhookId;
    }

    public void setWebhookId(String webhookId) {
        this.webhookId = webhookId;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

    public String getTargetUrl() {
        return targetUrl;
    }

    public void setTargetUrl(String targetUrl) {
        this.targetUrl = targetUrl;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public void setLastAttemptAt(Instant lastAttemptAt) {
        this.lastAttemptAt = lastAttemptAt;
    }

    public Instant getNextRetryAt() {
        return nextRetryAt;
    }

    public void setNextRetryAt(Instant nextRetryAt) {
        this.nextRetryAt = nextRetryAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
