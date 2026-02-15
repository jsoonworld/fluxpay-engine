package com.fluxpay.engine.infrastructure.config;

import com.fluxpay.engine.domain.port.outbound.OrderRepository;
import com.fluxpay.engine.domain.port.outbound.PaymentRepository;
import com.fluxpay.engine.domain.port.outbound.PgClient;
import com.fluxpay.engine.domain.port.outbound.RefundRepository;
import com.fluxpay.engine.domain.service.OrderService;
import com.fluxpay.engine.domain.service.PaymentService;
import com.fluxpay.engine.domain.service.RefundService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration for domain service beans.
 * Follows hexagonal architecture by keeping domain layer free of Spring annotations.
 */
@Configuration
public class DomainConfig {

    @Bean
    public OrderService orderService(OrderRepository orderRepository) {
        return new OrderService(orderRepository);
    }

    @Bean
    public PaymentService paymentService(PaymentRepository paymentRepository, PgClient pgClient) {
        return new PaymentService(paymentRepository, pgClient);
    }

    @Bean
    public RefundService refundService(RefundRepository refundRepository,
                                       PaymentRepository paymentRepository,
                                       @Value("${fluxpay.refund.period-days:7}") int refundPeriodDays,
                                       @Value("${fluxpay.refund.max-partial-refunds:10}") int maxPartialRefunds) {
        return new RefundService(refundRepository, paymentRepository, refundPeriodDays, maxPartialRefunds);
    }
}
