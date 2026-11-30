package com.example.ecommerce.bootstrap;

import com.example.ecommerce.cart.application.usecase.CartUseCases;
import com.example.ecommerce.cart.application.port.CartRepository;
import com.example.ecommerce.catalogue.api.ProductCatalogue;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the cart line use cases, which depend on the catalogue's published contract. */
@Configuration(proxyBeanMethods = false)
public class CartUseCaseConfiguration {

    @Bean
    public CartUseCases cartUseCases(CartRepository cartRepository, ProductCatalogue productCatalogue,
                                     UnitOfWork unitOfWork, IdGenerator idGenerator, Clock clock) {
        return new CartUseCases(cartRepository, productCatalogue, unitOfWork, idGenerator, clock);
    }
}
