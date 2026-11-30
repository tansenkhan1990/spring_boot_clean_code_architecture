package com.example.ecommerce.shared.application.port;

import java.time.Instant;

/** Time is an explicit dependency so that domain and application logic stay deterministic. */
public interface Clock {

    Instant now();
}
