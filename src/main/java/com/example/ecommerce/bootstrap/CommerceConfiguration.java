package com.example.ecommerce.bootstrap;

import com.example.ecommerce.cart.application.CartOperationsService;
import com.example.ecommerce.cart.application.port.CartRepository;
import com.example.ecommerce.cart.infrastructure.persistence.CartPersistenceAdapter;
import com.example.ecommerce.cart.infrastructure.persistence.ShoppingCartJpaRepository;
import com.example.ecommerce.inventory.application.ReleaseExpiredReservations;
import com.example.ecommerce.inventory.application.StockServiceUseCase;
import com.example.ecommerce.inventory.application.port.InventoryRepository;
import com.example.ecommerce.inventory.application.port.ReservationRepository;
import com.example.ecommerce.inventory.infrastructure.persistence.InventoryItemJpaRepository;
import com.example.ecommerce.inventory.infrastructure.persistence.InventoryPersistenceAdapter;
import com.example.ecommerce.inventory.infrastructure.persistence.ReservationPersistenceAdapter;
import com.example.ecommerce.inventory.infrastructure.persistence.StockReservationJpaRepository;
import com.example.ecommerce.order.application.OrderLifecycleService;
import com.example.ecommerce.order.application.port.OrderRepository;
import com.example.ecommerce.order.application.usecase.CancelOrder;
import com.example.ecommerce.order.application.usecase.GetOrder;
import com.example.ecommerce.order.application.usecase.ListCustomerOrders;
import com.example.ecommerce.order.infrastructure.persistence.OrderJpaRepository;
import com.example.ecommerce.order.infrastructure.persistence.OrderPersistenceAdapter;
import com.example.ecommerce.payment.application.PaymentOperationsService;
import com.example.ecommerce.payment.application.port.PaymentGateway;
import com.example.ecommerce.payment.application.port.PaymentRepository;
import com.example.ecommerce.payment.application.usecase.GetPayment;
import com.example.ecommerce.payment.infrastructure.gateway.SimulatedPaymentGateway;
import com.example.ecommerce.payment.infrastructure.persistence.PaymentJpaRepository;
import com.example.ecommerce.payment.infrastructure.persistence.PaymentPersistenceAdapter;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the cart, inventory, order and payment modules. */
@Configuration(proxyBeanMethods = false)
public class CommerceConfiguration {

    @Bean
    public CartRepository cartRepository(ShoppingCartJpaRepository repository, OutboxStore outboxStore) {
        return new CartPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public CartOperationsService cartOperationsService(CartRepository cartRepository, UnitOfWork unitOfWork,
                                                       Clock clock) {
        return new CartOperationsService(cartRepository, unitOfWork, clock);
    }

    @Bean
    public InventoryRepository inventoryRepository(InventoryItemJpaRepository repository,
                                                   OutboxStore outboxStore) {
        return new InventoryPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public ReservationRepository reservationRepository(StockReservationJpaRepository repository,
                                                       OutboxStore outboxStore) {
        return new ReservationPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public StockServiceUseCase stockServiceUseCase(InventoryRepository inventoryRepository,
                                                   ReservationRepository reservationRepository,
                                                   UnitOfWork unitOfWork, IdGenerator idGenerator, Clock clock,
                                                   AppProperties properties) {
        return new StockServiceUseCase(inventoryRepository, reservationRepository, unitOfWork, idGenerator,
                clock, properties.checkout().reservationTtl());
    }

    @Bean
    public ReleaseExpiredReservations releaseExpiredReservations(ReservationRepository reservationRepository,
                                                                 InventoryRepository inventoryRepository,
                                                                 UnitOfWork unitOfWork, Clock clock) {
        return new ReleaseExpiredReservations(reservationRepository, inventoryRepository, unitOfWork, clock);
    }

    @Bean
    public OrderRepository orderRepository(OrderJpaRepository repository, OutboxStore outboxStore) {
        return new OrderPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public OrderLifecycleService orderLifecycleService(OrderRepository orderRepository, UnitOfWork unitOfWork,
                                                       IdGenerator idGenerator) {
        return new OrderLifecycleService(orderRepository, unitOfWork, idGenerator);
    }

    @Bean
    public GetOrder getOrder(OrderRepository orderRepository, UnitOfWork unitOfWork) {
        return new GetOrder(orderRepository, unitOfWork);
    }

    @Bean
    public ListCustomerOrders listCustomerOrders(OrderRepository orderRepository, UnitOfWork unitOfWork) {
        return new ListCustomerOrders(orderRepository, unitOfWork);
    }

    @Bean
    public CancelOrder cancelOrder(OrderRepository orderRepository, StockServiceUseCase stockServiceUseCase,
                                   UnitOfWork unitOfWork, Clock clock) {
        return new CancelOrder(orderRepository, stockServiceUseCase, unitOfWork, clock);
    }

    @Bean
    public PaymentRepository paymentRepository(PaymentJpaRepository repository, OutboxStore outboxStore) {
        return new PaymentPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public PaymentGateway paymentGateway(AppProperties properties) {
        return new SimulatedPaymentGateway(properties.payment().simulator().declineSuffix(),
                properties.payment().simulator().ambiguousSuffix());
    }

    @Bean
    public PaymentOperationsService paymentOperationsService(PaymentRepository paymentRepository,
                                                             PaymentGateway paymentGateway,
                                                             UnitOfWork unitOfWork, IdGenerator idGenerator,
                                                             Clock clock,
                                                             @org.springframework.beans.factory.annotation.Value("${app.payment.provider:simulator}") String providerName) {
        return new PaymentOperationsService(paymentRepository, paymentGateway, unitOfWork, idGenerator, clock,
                providerName);
    }

    @Bean
    public GetPayment getPayment(PaymentRepository paymentRepository, UnitOfWork unitOfWork) {
        return new GetPayment(paymentRepository, unitOfWork);
    }

    @Bean
    public com.example.ecommerce.payment.application.usecase.ConfirmPayment confirmPayment(
            PaymentRepository paymentRepository, PaymentOperationsService paymentOperationsService,
            UnitOfWork unitOfWork, Clock clock) {
        return new com.example.ecommerce.payment.application.usecase.ConfirmPayment(paymentRepository,
                paymentOperationsService, unitOfWork, clock);
    }
}
