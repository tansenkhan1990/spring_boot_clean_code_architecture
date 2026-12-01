package com.example.ecommerce;

import com.example.ecommerce.bootstrap.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application entry point.
 *
 * <p>Component scanning is limited to the composition root and the inbound HTTP adapters, which
 * live in each module's {@code infrastructure.web} package. The domain and application layers
 * contain no Spring annotations at all, and the infrastructure adapters are instantiated
 * explicitly by the {@code bootstrap} configuration classes. That is what keeps the dependency
 * direction pointing inwards.</p>
 */
@SpringBootApplication(scanBasePackages = {
        "com.example.ecommerce.bootstrap",
        "com.example.ecommerce.shared.infrastructure.web",
        "com.example.ecommerce.identity.infrastructure.web",
        "com.example.ecommerce.customer.infrastructure.web",
        "com.example.ecommerce.catalogue.infrastructure.web",
        "com.example.ecommerce.cart.infrastructure.web",
        "com.example.ecommerce.order.infrastructure.web",
        "com.example.ecommerce.checkout.infrastructure.web"
})
@EnableConfigurationProperties(AppProperties.class)
@EnableScheduling
public class EcommerceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcommerceApplication.class, args);
    }
}
