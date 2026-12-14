package com.bankx.risk;

import io.smallrye.mutiny.Uni;
import io.smallrye.faulttolerance.api.CircuitBreakerName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;

@ApplicationScoped
public class RemoteRiskService {
    @Inject @RestClient RiskHttpClient client;

    @Retry(maxRetries = 2, delay = 200)
    @CircuitBreaker(requestVolumeThreshold = 4, failureRatio = 0.5, delay = 10000, successThreshold = 2)
    @CircuitBreakerName("riskClient")
    @Timeout(1000)
    public Uni<Boolean> isAllowed(String currency, String type, BigDecimal amount, boolean fail, long delayMs) {
        return client.allow(currency, type, amount, fail, delayMs);
    }
}
