package com.example.ecommerce.shared.infrastructure.time;

import com.example.ecommerce.shared.application.port.Clock;

import java.time.Instant;

public final class SystemClock implements Clock {

    @Override
    public Instant now() {
        return Instant.now();
    }
}
