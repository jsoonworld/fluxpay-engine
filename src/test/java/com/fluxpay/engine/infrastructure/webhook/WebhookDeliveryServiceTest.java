package com.fluxpay.engine.infrastructure.webhook;

import com.fluxpay.engine.domain.model.webhook.Webhook;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.*;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookDeliveryServiceTest {

    private MockWebServer mockWebServer;
    private WebhookDeliveryService deliveryService;
    private WebhookSigner signer;

    @BeforeEach
    void setUp() throws IOException {
        mockWebServer = new MockWebServer();
        mockWebServer.start();
        signer = new WebhookSigner();
        deliveryService = new WebhookDeliveryService(
            WebClient.builder(),
            signer,
            Duration.ofSeconds(5)
        );
    }

    @AfterEach
    void tearDown() throws IOException {
        mockWebServer.shutdown();
    }

    @Nested
    @DisplayName("deliver")
    class DeliverTests {

        @Test
        @DisplayName("should return true when target responds with 2xx")
        void shouldReturnTrueOn2xx() {
            mockWebServer.enqueue(new MockResponse().setResponseCode(200).setBody("OK"));

            String targetUrl = mockWebServer.url("/webhook").toString();
            Webhook webhook = Webhook.create("payment.confirmed", "{\"paymentId\":\"pay_123\"}", targetUrl);
            String secret = "test-secret";

            StepVerifier.create(deliveryService.deliver(webhook, secret))
                .expectNext(true)
                .verifyComplete();
        }

        @Test
        @DisplayName("should send correct headers with signature")
        void shouldSendCorrectHeaders() throws InterruptedException {
            mockWebServer.enqueue(new MockResponse().setResponseCode(200));

            String targetUrl = mockWebServer.url("/webhook").toString();
            Webhook webhook = Webhook.create("payment.confirmed", "{\"id\":\"123\"}", targetUrl);
            String secret = "test-secret";

            deliveryService.deliver(webhook, secret).block();

            RecordedRequest request = mockWebServer.takeRequest();
            assertThat(request.getHeader("Content-Type")).contains("application/json");
            assertThat(request.getHeader("X-Webhook-Id")).isEqualTo(webhook.getId().value());
            assertThat(request.getHeader("X-Webhook-Signature")).isNotBlank();
            assertThat(request.getHeader("X-Webhook-Timestamp")).isNotBlank();
        }

        @Test
        @DisplayName("should return false when target responds with 4xx")
        void shouldReturnFalseOn4xx() {
            mockWebServer.enqueue(new MockResponse().setResponseCode(400).setBody("Bad Request"));

            String targetUrl = mockWebServer.url("/webhook").toString();
            Webhook webhook = Webhook.create("payment.confirmed", "{}", targetUrl);

            StepVerifier.create(deliveryService.deliver(webhook, "secret"))
                .expectNext(false)
                .verifyComplete();
        }

        @Test
        @DisplayName("should return false when target responds with 5xx")
        void shouldReturnFalseOn5xx() {
            mockWebServer.enqueue(new MockResponse().setResponseCode(500).setBody("Server Error"));

            String targetUrl = mockWebServer.url("/webhook").toString();
            Webhook webhook = Webhook.create("payment.confirmed", "{}", targetUrl);

            StepVerifier.create(deliveryService.deliver(webhook, "secret"))
                .expectNext(false)
                .verifyComplete();
        }

        @Test
        @DisplayName("should return false when connection fails")
        void shouldReturnFalseOnConnectionError() {
            Webhook webhook = Webhook.create("payment.confirmed", "{}",
                "http://localhost:1/nonexistent");

            StepVerifier.create(deliveryService.deliver(webhook, "secret"))
                .expectNext(false)
                .verifyComplete();
        }

        @Test
        @DisplayName("should verify signature is valid")
        void shouldSendValidSignature() throws InterruptedException {
            mockWebServer.enqueue(new MockResponse().setResponseCode(200));

            String targetUrl = mockWebServer.url("/webhook").toString();
            String payload = "{\"test\":\"data\"}";
            Webhook webhook = Webhook.create("payment.confirmed", payload, targetUrl);
            String secret = "my-hmac-secret";

            deliveryService.deliver(webhook, secret).block();

            RecordedRequest request = mockWebServer.takeRequest();
            String signature = request.getHeader("X-Webhook-Signature");
            String timestamp = request.getHeader("X-Webhook-Timestamp");

            assertThat(signer.verify(signature, payload, timestamp, secret)).isTrue();
        }
    }
}
