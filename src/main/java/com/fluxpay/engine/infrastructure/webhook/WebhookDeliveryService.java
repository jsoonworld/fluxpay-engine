package com.fluxpay.engine.infrastructure.webhook;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;

/**
 * Sends outbound webhook HTTP POST requests to target URLs.
 * Signs payloads with HMAC-SHA256 for verification by the receiver.
 */
public class WebhookDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryService.class);

    private final WebClient webClient;
    private final WebhookSigner signer;
    private final Duration timeout;

    public WebhookDeliveryService(WebClient.Builder webClientBuilder,
                                   WebhookSigner signer,
                                   Duration timeout) {
        this.webClient = webClientBuilder.build();
        this.signer = signer;
        this.timeout = timeout;
    }

    /**
     * Delivers a webhook payload to the target URL.
     *
     * @param webhook the webhook to deliver
     * @param secret  the HMAC signing secret for this tenant
     * @return Mono<Boolean> - true if delivered successfully (2xx), false otherwise
     */
    public Mono<Boolean> deliver(Webhook webhook, String secret) {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String signature = signer.sign(webhook.getPayload(), timestamp, secret);

        log.debug("Delivering webhook: id={}, targetUrl={}", webhook.getId(), webhook.getTargetUrl());

        return webClient.post()
            .uri(webhook.getTargetUrl())
            .contentType(MediaType.APPLICATION_JSON)
            .header("X-Webhook-Id", webhook.getId().value())
            .header("X-Webhook-Signature", signature)
            .header("X-Webhook-Timestamp", timestamp)
            .bodyValue(webhook.getPayload())
            .retrieve()
            .toBodilessEntity()
            .timeout(timeout)
            .map(response -> {
                log.debug("Webhook delivered: id={}, status={}", webhook.getId(), response.getStatusCode());
                return true;
            })
            .onErrorResume(error -> {
                log.warn("Webhook delivery failed: id={}, error={}", webhook.getId(), error.getMessage());
                return Mono.just(false);
            });
    }
}
