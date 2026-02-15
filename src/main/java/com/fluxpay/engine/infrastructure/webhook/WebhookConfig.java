package com.fluxpay.engine.infrastructure.webhook;

import com.fluxpay.engine.domain.port.outbound.WebhookRepository;
import com.fluxpay.engine.domain.service.WebhookService;
import com.fluxpay.engine.infrastructure.persistence.repository.WebhookSecretR2dbcRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Configuration for webhook delivery infrastructure.
 */
@Configuration
@EnableConfigurationProperties(WebhookProperties.class)
public class WebhookConfig {

    @Bean
    public WebhookService webhookService(WebhookRepository webhookRepository) {
        return new WebhookService(webhookRepository);
    }

    @Bean
    public WebhookDeliveryService webhookDeliveryService(WebClient.Builder webClientBuilder,
                                                          WebhookSigner webhookSigner,
                                                          WebhookProperties properties) {
        return new WebhookDeliveryService(webClientBuilder, webhookSigner, properties.getOutbound().timeout());
    }

    @Bean
    public WebhookScheduler webhookScheduler(WebhookRepository webhookRepository,
                                              WebhookDeliveryService deliveryService,
                                              WebhookSecretR2dbcRepository secretRepository,
                                              WebhookProperties properties) {
        return new WebhookScheduler(
            webhookRepository,
            deliveryService,
            secretRepository,
            properties.getOutbound().initialDelay(),
            properties.getOutbound().maxDelay()
        );
    }
}
