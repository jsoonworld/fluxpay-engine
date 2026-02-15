package com.fluxpay.engine.infrastructure.webhook;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuration properties for webhook delivery.
 */
@ConfigurationProperties(prefix = "fluxpay.webhook")
public class WebhookProperties {

    private final Outbound outbound;
    private final Inbound inbound;

    public WebhookProperties(Outbound outbound, Inbound inbound) {
        this.outbound = outbound != null ? outbound : new Outbound(5, Duration.ofSeconds(1), Duration.ofSeconds(16), Duration.ofSeconds(10));
        this.inbound = inbound != null ? inbound : new Inbound(300);
    }

    public Outbound getOutbound() {
        return outbound;
    }

    public Inbound getInbound() {
        return inbound;
    }

    public record Outbound(
        int maxRetries,
        Duration initialDelay,
        Duration maxDelay,
        Duration timeout
    ) {
        public Outbound {
            if (maxRetries < 0) {
                throw new IllegalArgumentException("maxRetries cannot be negative");
            }
        }
    }

    public record Inbound(
        int signatureTolerance
    ) {}
}
