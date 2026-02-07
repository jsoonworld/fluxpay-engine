package com.fluxpay.engine.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;

public record PgWebhookRequest(
    @NotBlank(message = "Event type is required")
    String eventType,

    @NotBlank(message = "Payment key is required")
    String paymentKey,

    String orderId,
    String status,
    String transactionId,
    String approvedAt,
    String failureMessage
) {}
