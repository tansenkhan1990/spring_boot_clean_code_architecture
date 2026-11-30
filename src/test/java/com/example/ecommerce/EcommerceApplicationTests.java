package com.example.ecommerce;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the wiring: every use case, adapter and controller must be resolvable from the context.
 * A missing bean is a startup failure in production, so it must be a test failure here.
 *
 * <p>Runs against a real PostgreSQL container, so Flyway migrations and Hibernate schema
 * validation are exercised exactly as they are in production.</p>
 */
@SpringBootTest
@Import(PostgresTestContainer.class)
@ActiveProfiles("test")
class EcommerceApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoadsWithEveryUseCaseWired() {
        assertThat(context.getBean(com.example.ecommerce.checkout.application.CheckoutUseCase.class)).isNotNull();
        assertThat(context.getBean(com.example.ecommerce.cart.application.usecase.CartUseCases.class)).isNotNull();
        assertThat(context.getBean(com.example.ecommerce.identity.application.usecase.RegisterCustomer.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.identity.application.usecase.AuthenticateCustomer.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.catalogue.application.usecase.CreateProduct.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.order.application.usecase.CancelOrder.class)).isNotNull();
        assertThat(context.getBean(com.example.ecommerce.payment.application.PaymentOperationsService.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.inventory.application.StockServiceUseCase.class))
                .isNotNull();
    }

    @Test
    void everyRepositoryPortHasAnAdapter() {
        assertThat(context.getBean(com.example.ecommerce.cart.application.port.CartRepository.class)).isNotNull();
        assertThat(context.getBean(com.example.ecommerce.order.application.port.OrderRepository.class)).isNotNull();
        assertThat(context.getBean(com.example.ecommerce.payment.application.port.PaymentRepository.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.inventory.application.port.InventoryRepository.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.inventory.application.port.ReservationRepository.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.catalogue.application.port.ProductRepository.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.catalogue.application.port.CategoryRepository.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.customer.application.port.CustomerRepository.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.identity.application.port.AccountRepository.class))
                .isNotNull();
        assertThat(context.getBean(com.example.ecommerce.identity.application.port.RefreshTokenRepository.class))
                .isNotNull();
    }
}
