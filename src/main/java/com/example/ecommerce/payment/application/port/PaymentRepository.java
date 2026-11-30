package com.example.ecommerce.payment.application.port;

import com.example.ecommerce.payment.domain.Payment;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository {

    void save(Payment payment);

    Optional<Payment> findById(PaymentId paymentId);

    Optional<Payment> findByIdForUpdate(PaymentId paymentId);

    Optional<Payment> findByProviderReference(String provider, String providerReference);

    Optional<Payment> findByOrderId(UUID orderId);

    List<Payment> findUnresolved(Instant updatedBefore, int limit);
}
