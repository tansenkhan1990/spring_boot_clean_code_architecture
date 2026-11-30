package com.example.ecommerce;

import com.example.ecommerce.bootstrap.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application entry point.
 *
 * <p>Component scanning is deliberately limited to the {@code bootstrap} and {@code web} packages:
 * the domain and application layers contain no Spring annotations at all, and the infrastructure
 * adapters are instantiated explicitly by the {@code bootstrap} configuration classes. That is what
 * keeps the dependency direction pointing inwards.</p>
 */
@SpringBootApplication(scanBasePackages = {
        "com.example.ecommerce.bootstrap",
        "com.example.ecommerce.web"
})
@EnableConfigurationProperties(AppProperties.class)
@EnableScheduling
public class EcommerceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcommerceApplication.class, args);
    }
}
