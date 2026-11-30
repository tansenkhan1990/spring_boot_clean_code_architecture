package com.example.ecommerce.bootstrap;

import com.example.ecommerce.cart.application.CartOperationsService;
import com.example.ecommerce.catalogue.application.CatalogueQueryService;
import com.example.ecommerce.checkout.application.CheckoutUseCase;
import com.example.ecommerce.checkout.application.HandlePaymentWebhook;
import com.example.ecommerce.checkout.application.ReconcilePayments;
import com.example.ecommerce.customer.application.CustomerDirectoryService;
import com.example.ecommerce.inventory.application.StockServiceUseCase;
import com.example.ecommerce.order.application.OrderLifecycleService;
import com.example.ecommerce.payment.api.PaymentWebhookVerifier;
import com.example.ecommerce.payment.application.PaymentOperationsService;
import com.example.ecommerce.payment.infrastructure.gateway.HmacPaymentWebhookVerifier;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.IdempotencyStore;
import com.example.ecommerce.shared.application.port.InboxStore;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the checkout module. Checkout is the only orchestrator that reaches across bounded
 * contexts, and it does so exclusively through their published {@code api} interfaces.
 */
@Configuration(proxyBeanMethods = false)
public class CheckoutConfiguration {

    @Bean
    public PaymentWebhookVerifier paymentWebhookVerifier(AppProperties properties) {
        return new HmacPaymentWebhookVerifier(properties.payment().webhookSecret());
    }

    @Bean
    public CheckoutUseCase checkoutUseCase(CustomerDirectoryService customerDirectoryService,
                                           CartOperationsService cartOperationsService,
                                           CatalogueQueryService catalogueQueryService,
                                           StockServiceUseCase stockServiceUseCase,
                                           OrderLifecycleService orderLifecycleService,
                                           PaymentOperationsService paymentOperationsService,
                                           IdempotencyStore idempotencyStore, UnitOfWork unitOfWork, Clock clock,
                                           IdGenerator idGenerator, AppProperties properties) {
        return new CheckoutUseCase(customerDirectoryService, cartOperationsService, catalogueQueryService,
                stockServiceUseCase, orderLifecycleService, paymentOperationsService, idempotencyStore,
                unitOfWork, clock, idGenerator, properties.checkout().claimTtl());
    }

    @Bean
    public HandlePaymentWebhook handlePaymentWebhook(PaymentWebhookVerifier paymentWebhookVerifier,
                                                     PaymentOperationsService paymentOperationsService,
                                                     OrderLifecycleService orderLifecycleService,
                                                     StockServiceUseCase stockServiceUseCase,
                                                     CartOperationsService cartOperationsService,
                                                     InboxStore inboxStore, UnitOfWork unitOfWork, Clock clock) {
        return new HandlePaymentWebhook(paymentWebhookVerifier, paymentOperationsService, orderLifecycleService,
                stockServiceUseCase, cartOperationsService, inboxStore, unitOfWork, clock);
    }

    @Bean
    public ReconcilePayments reconcilePayments(PaymentOperationsService paymentOperationsService,
                                               OrderLifecycleService orderLifecycleService,
                                               StockServiceUseCase stockServiceUseCase,
                                               CartOperationsService cartOperationsService,
                                               UnitOfWork unitOfWork, Clock clock) {
        return new ReconcilePayments(paymentOperationsService, orderLifecycleService, stockServiceUseCase,
                cartOperationsService, unitOfWork, clock);
    }
}
