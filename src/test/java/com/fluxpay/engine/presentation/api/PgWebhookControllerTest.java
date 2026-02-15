package com.fluxpay.engine.presentation.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fluxpay.engine.domain.model.common.Currency;
import com.fluxpay.engine.domain.model.common.Money;
import com.fluxpay.engine.domain.model.order.OrderId;
import com.fluxpay.engine.domain.model.payment.Payment;
import com.fluxpay.engine.domain.model.payment.PaymentId;
import com.fluxpay.engine.domain.model.payment.PaymentMethod;
import com.fluxpay.engine.domain.model.payment.PaymentStatus;
import com.fluxpay.engine.domain.port.outbound.PaymentRepository;
import com.fluxpay.engine.infrastructure.idempotency.IdempotencyService;
import com.fluxpay.engine.infrastructure.webhook.WebhookSigner;
import com.fluxpay.engine.presentation.dto.request.PgWebhookRequest;
import com.fluxpay.engine.presentation.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@WebFluxTest(PgWebhookController.class)
@Import(GlobalExceptionHandler.class)
@TestPropertySource(properties = {
    "fluxpay.pg.toss.secret-key=test-secret-key",
    "fluxpay.webhook.inbound.signature-tolerance=300",
    "fluxpay.tenant.enabled=false"
})
class PgWebhookControllerTest {

    private static final String WEBHOOK_URL = "/api/v1/webhooks/pg";
    private static final String SIGNATURE_HEADER = "X-Webhook-Signature";
    private static final String TIMESTAMP_HEADER = "X-Webhook-Timestamp";
    private static final String PG_SECRET_KEY = "test-secret-key";
    private static final String TEST_PAYMENT_KEY = "pg_key_abc123";

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private PaymentRepository paymentRepository;

    @MockBean
    private WebhookSigner webhookSigner;

    @MockBean
    private IdempotencyService idempotencyService;

    private Payment approvedPayment;
    private String currentTimestamp;

    @BeforeEach
    void setUp() {
        currentTimestamp = String.valueOf(Instant.now().getEpochSecond());

        approvedPayment = Payment.restore(
            PaymentId.generate(),
            OrderId.of(UUID.randomUUID()),
            Money.of(BigDecimal.valueOf(10000), Currency.KRW),
            PaymentStatus.APPROVED,
            PaymentMethod.card(),
            "tx_123",
            TEST_PAYMENT_KEY,
            null,
            Instant.now().minusSeconds(60),
            Instant.now().minusSeconds(30),
            Instant.now().minusSeconds(30),
            null,
            null
        );
    }

    private String buildWebhookBody(String eventType, String paymentKey) throws JsonProcessingException {
        PgWebhookRequest request = new PgWebhookRequest(
            eventType, paymentKey, "order_123", "DONE", "tx_456", "2026-02-07T10:00:00Z", null
        );
        return objectMapper.writeValueAsString(request);
    }

    private String buildFailedWebhookBody(String paymentKey, String failureMessage) throws JsonProcessingException {
        PgWebhookRequest request = new PgWebhookRequest(
            "payment.failed", paymentKey, "order_123", "FAILED", null, null, failureMessage
        );
        return objectMapper.writeValueAsString(request);
    }

    @Nested
    @DisplayName("Signature Verification")
    class SignatureVerificationTests {

        @Test
        @DisplayName("should return 401 when signature header is missing")
        void shouldReturn401OnMissingSignature() {
            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(TIMESTAMP_HEADER, currentTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"eventType\":\"payment.confirmed\",\"paymentKey\":\"key_123\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.error.code").isEqualTo("VAL_006");
        }

        @Test
        @DisplayName("should return 401 when timestamp header is missing")
        void shouldReturn401OnMissingTimestamp() {
            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "some-signature")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"eventType\":\"payment.confirmed\",\"paymentKey\":\"key_123\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.error.code").isEqualTo("VAL_006");
        }

        @Test
        @DisplayName("should return 401 when signature is invalid")
        void shouldReturn401OnInvalidSignature() throws Exception {
            String body = buildWebhookBody("payment.confirmed", TEST_PAYMENT_KEY);

            when(webhookSigner.verify(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(false);

            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "invalid-signature")
                .header(TIMESTAMP_HEADER, currentTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.error.code").isEqualTo("VAL_006");
        }

        @Test
        @DisplayName("should return 401 when timestamp is expired")
        void shouldReturn401OnExpiredTimestamp() throws Exception {
            String expiredTimestamp = String.valueOf(Instant.now().minusSeconds(600).getEpochSecond());
            String body = buildWebhookBody("payment.confirmed", TEST_PAYMENT_KEY);

            when(webhookSigner.verify(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(true);

            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "valid-signature")
                .header(TIMESTAMP_HEADER, expiredTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.error.code").isEqualTo("VAL_006");
        }
    }

    @Nested
    @DisplayName("Valid Webhook Processing")
    class ValidWebhookTests {

        @Test
        @DisplayName("should return 200 on valid confirmed webhook event")
        void shouldReturn200OnValidWebhook() throws Exception {
            String body = buildWebhookBody("payment.confirmed", TEST_PAYMENT_KEY);

            when(webhookSigner.verify(anyString(), eq(body), eq(currentTimestamp), eq(PG_SECRET_KEY)))
                .thenReturn(true);
            when(paymentRepository.findByPgPaymentKey(TEST_PAYMENT_KEY))
                .thenReturn(Mono.just(approvedPayment));
            when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "valid-signature")
                .header(TIMESTAMP_HEADER, currentTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.success").isEqualTo(true);

            verify(paymentRepository).save(any(Payment.class));
        }

        @Test
        @DisplayName("should handle payment.failed event and update payment")
        void shouldHandlePaymentFailedEvent() throws Exception {
            // Use a payment in PROCESSING state for the failed event
            Payment processingPayment = Payment.restore(
                PaymentId.generate(),
                OrderId.of(UUID.randomUUID()),
                Money.of(BigDecimal.valueOf(10000), Currency.KRW),
                PaymentStatus.PROCESSING,
                PaymentMethod.card(),
                null,
                TEST_PAYMENT_KEY,
                null,
                Instant.now().minusSeconds(60),
                Instant.now().minusSeconds(30),
                null,
                null,
                null
            );

            String body = buildFailedWebhookBody(TEST_PAYMENT_KEY, "Insufficient funds");

            when(webhookSigner.verify(anyString(), eq(body), eq(currentTimestamp), eq(PG_SECRET_KEY)))
                .thenReturn(true);
            when(paymentRepository.findByPgPaymentKey(TEST_PAYMENT_KEY))
                .thenReturn(Mono.just(processingPayment));
            when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "valid-signature")
                .header(TIMESTAMP_HEADER, currentTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.success").isEqualTo(true);

            verify(paymentRepository).save(any(Payment.class));
        }

        @Test
        @DisplayName("should return 200 when payment not found (don't cause PG retry)")
        void shouldReturn200OnPaymentNotFound() throws Exception {
            String body = buildWebhookBody("payment.confirmed", "unknown_key");

            when(webhookSigner.verify(anyString(), eq(body), eq(currentTimestamp), eq(PG_SECRET_KEY)))
                .thenReturn(true);
            when(paymentRepository.findByPgPaymentKey("unknown_key"))
                .thenReturn(Mono.empty());

            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "valid-signature")
                .header(TIMESTAMP_HEADER, currentTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.success").isEqualTo(true);

            verify(paymentRepository, never()).save(any(Payment.class));
        }

        @Test
        @DisplayName("should return 200 on out-of-order event (payment already in later state)")
        void shouldReturn200OnOutOfOrderEvent() throws Exception {
            // Payment already CONFIRMED, receiving a "payment.approved" event (earlier state)
            Payment confirmedPayment = Payment.restore(
                PaymentId.generate(),
                OrderId.of(UUID.randomUUID()),
                Money.of(BigDecimal.valueOf(10000), Currency.KRW),
                PaymentStatus.CONFIRMED,
                PaymentMethod.card(),
                "tx_123",
                TEST_PAYMENT_KEY,
                null,
                Instant.now().minusSeconds(120),
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(60),
                Instant.now().minusSeconds(10),
                null
            );

            String body = buildWebhookBody("payment.approved", TEST_PAYMENT_KEY);

            when(webhookSigner.verify(anyString(), eq(body), eq(currentTimestamp), eq(PG_SECRET_KEY)))
                .thenReturn(true);
            when(paymentRepository.findByPgPaymentKey(TEST_PAYMENT_KEY))
                .thenReturn(Mono.just(confirmedPayment));

            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "valid-signature")
                .header(TIMESTAMP_HEADER, currentTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.success").isEqualTo(true);

            // Should NOT save since this is an outdated event
            verify(paymentRepository, never()).save(any(Payment.class));
        }

        @Test
        @DisplayName("should return 200 on unknown event type (acknowledge but don't process)")
        void shouldReturn200OnUnknownEventType() throws Exception {
            String body = buildWebhookBody("payment.unknown_event", TEST_PAYMENT_KEY);

            when(webhookSigner.verify(anyString(), eq(body), eq(currentTimestamp), eq(PG_SECRET_KEY)))
                .thenReturn(true);
            when(paymentRepository.findByPgPaymentKey(TEST_PAYMENT_KEY))
                .thenReturn(Mono.just(approvedPayment));

            webTestClient.post()
                .uri(WEBHOOK_URL)
                .header(SIGNATURE_HEADER, "valid-signature")
                .header(TIMESTAMP_HEADER, currentTimestamp)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.success").isEqualTo(true);

            // Should NOT save since this is an unknown event
            verify(paymentRepository, never()).save(any(Payment.class));
        }
    }
}
