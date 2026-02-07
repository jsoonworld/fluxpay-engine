package com.fluxpay.engine.infrastructure.persistence.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;

/**
 * R2DBC entity for webhook_secrets table.
 */
@Table("webhook_secrets")
public class WebhookSecretEntity {

    @Id
    private Long id;

    @Column("tenant_id")
    private String tenantId;

    @Column("secret_key")
    private String secretKey;

    @Column("created_at")
    private Instant createdAt;

    @Column("rotated_at")
    private Instant rotatedAt;

    // Default constructor for R2DBC
    public WebhookSecretEntity() {
    }

    // All-args constructor
    public WebhookSecretEntity(Long id, String tenantId, String secretKey,
                               Instant createdAt, Instant rotatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.secretKey = secretKey;
        this.createdAt = createdAt;
        this.rotatedAt = rotatedAt;
    }

    // Getters and setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getRotatedAt() {
        return rotatedAt;
    }

    public void setRotatedAt(Instant rotatedAt) {
        this.rotatedAt = rotatedAt;
    }
}
