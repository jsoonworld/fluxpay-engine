package com.fluxpay.engine.presentation.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fluxpay.engine.domain.model.payment.Payment;
import com.fluxpay.engine.domain.model.payment.PaymentStatus;
import com.fluxpay.engine.domain.port.outbound.PaymentRepository;
import com.fluxpay.engine.infrastructure.webhook.WebhookSigner;
import com.fluxpay.engine.presentation.dto.ApiResponse;
import com.fluxpay.engine.presentation.dto.request.PgWebhookRequest;
import com.fluxpay.engine.presentation.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks")
public class PgWebhookController {

    private static final Logger log = LoggerFactory.getLogger(PgWebhookController.class);

    private static final Map<String, PaymentStatus> EVENT_TO_STATUS = Map.of(
        "payment.approved", PaymentStatus.APPROVED,
        "payment.confirmed", PaymentStatus.CONFIRMED,
        "payment.failed", PaymentStatus.FAILED
    );

    private final PaymentRepository paymentRepository;
    private final WebhookSigner webhookSigner;
    private final ObjectMapper objectMapper;
    private final String pgSecretKey;
    private final int signatureToleranceSeconds;

    public PgWebhookController(PaymentRepository paymentRepository,
                                WebhookSigner webhookSigner,
                                ObjectMapper objectMapper,
                                @Value("${fluxpay.pg.toss.secret-key}") String pgSecretKey,
                                @Value("${fluxpay.webhook.inbound.signature-tolerance:300}") int signatureToleranceSeconds) {
        this.paymentRepository = paymentRepository;
        this.webhookSigner = webhookSigner;
        this.objectMapper = objectMapper;
        this.pgSecretKey = pgSecretKey;
        this.signatureToleranceSeconds = signatureToleranceSeconds;
    }

    @PostMapping("/pg")
    public Mono<ResponseEntity<ApiResponse<Void>>> handlePgWebhook(
        @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
        @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestamp,
        @RequestBody String rawBody
    ) {
        // 1. Verify signature and timestamp headers
        if (signature == null || signature.isBlank() || timestamp == null || timestamp.isBlank()) {
            log.warn("PG webhook rejected: missing signature or timestamp header");
            return unauthorizedResponse();
        }

        // 2. Verify HMAC signature
        if (!webhookSigner.verify(signature, rawBody, timestamp, pgSecretKey)) {
            log.warn("PG webhook rejected: invalid signature");
            return unauthorizedResponse();
        }

        // 3. Check timestamp tolerance
        try {
            long webhookEpoch = Long.parseLong(timestamp);
            long nowEpoch = Instant.now().getEpochSecond();
            if (Math.abs(nowEpoch - webhookEpoch) > signatureToleranceSeconds) {
                log.warn("PG webhook rejected: timestamp expired. webhook={}, now={}, tolerance={}s",
                    webhookEpoch, nowEpoch, signatureToleranceSeconds);
                return unauthorizedResponse();
            }
        } catch (NumberFormatException e) {
            log.warn("PG webhook rejected: invalid timestamp format: {}", timestamp);
            return unauthorizedResponse();
        }

        // 4. Parse request body
        PgWebhookRequest request;
        try {
            request = objectMapper.readValue(rawBody, PgWebhookRequest.class);
        } catch (Exception e) {
            log.warn("PG webhook: failed to parse request body", e);
            return okResponse();
        }

        log.info("PG webhook received: eventType={}, paymentKey={}", request.eventType(), request.paymentKey());

        // 5. Find payment by PG payment key
        return paymentRepository.findByPgPaymentKey(request.paymentKey())
            .flatMap(payment -> processWebhookEvent(payment, request))
            .switchIfEmpty(Mono.defer(() -> {
                log.warn("PG webhook: payment not found for paymentKey={}", request.paymentKey());
                return okResponse();
            }));
    }

    private Mono<ResponseEntity<ApiResponse<Void>>> processWebhookEvent(Payment payment, PgWebhookRequest request) {
        PaymentStatus incomingStatus = EVENT_TO_STATUS.get(request.eventType());

        // 6. Unknown event type - acknowledge but don't process
        if (incomingStatus == null) {
            log.info("PG webhook: ignoring unknown event type={}", request.eventType());
            return okResponse();
        }

        // 7. Out-of-order check (except for FAILED which can come from any state)
        if (incomingStatus != PaymentStatus.FAILED
            && payment.getStatus().ordinal() >= incomingStatus.ordinal()) {
            log.info("PG webhook: ignoring outdated event. current={}, incoming={}",
                payment.getStatus(), incomingStatus);
            return okResponse();
        }

        // 8. Update payment state
        try {
            switch (incomingStatus) {
                case APPROVED -> {
                    // PG approval - already handled in client flow, but update if needed
                    if (payment.getStatus() == PaymentStatus.PROCESSING) {
                        String txId = request.transactionId() != null ? request.transactionId() : "pg_webhook";
                        payment.approve(txId, request.paymentKey());
                    } else {
                        log.info("PG webhook: skipping approve, payment not in PROCESSING state");
                        return okResponse();
                    }
                }
                case CONFIRMED -> payment.confirm();
                case FAILED -> {
                    if (payment.getStatus().isTerminal()) {
                        log.info("PG webhook: ignoring failed event, payment already in terminal state={}",
                            payment.getStatus());
                        return okResponse();
                    }
                    payment.fail(request.failureMessage());
                }
                default -> {
                    return okResponse();
                }
            }
        } catch (Exception e) {
            log.warn("PG webhook: failed to update payment state: {}", e.getMessage());
            return okResponse();
        }

        return paymentRepository.save(payment)
            .doOnSuccess(saved -> log.info("PG webhook: payment updated. id={}, status={}",
                saved.getId(), saved.getStatus()))
            .doOnError(error -> log.error("PG webhook: failed to save payment update", error))
            .then(okResponse())
            .onErrorResume(error -> okResponse());
    }

    private Mono<ResponseEntity<ApiResponse<Void>>> unauthorizedResponse() {
        return Mono.just(ResponseEntity
            .status(ErrorCode.INVALID_WEBHOOK_SIGNATURE.getHttpStatus())
            .body(ApiResponse.error(
                ErrorCode.INVALID_WEBHOOK_SIGNATURE.getCode(),
                ErrorCode.INVALID_WEBHOOK_SIGNATURE.getMessage())));
    }

    private Mono<ResponseEntity<ApiResponse<Void>>> okResponse() {
        return Mono.just(ResponseEntity.ok(ApiResponse.success(null)));
    }
}
