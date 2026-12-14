package com.bankx.risk;

import com.bankx.legacy.RiskService;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import org.jboss.logging.Logger;

@ApplicationScoped
public class RiskClient {
    private static final Logger LOG = Logger.getLogger(RiskClient.class);
    @Inject RemoteRiskService remote;
    @Inject RiskService legacy;

    public Uni<RiskDecision> isAllowed(String currency, String type, BigDecimal amount, boolean fail, long delayMs) {
        return remote.isAllowed(currency, type, amount, fail, delayMs)
                .map(allowed -> new RiskDecision(allowed, "REMOTE"))
                .onFailure().recoverWithUni(error -> {
                    LOG.warn("risk_remote_fallback", error);
                    return legacy.isAllowed(currency, type, amount)
                            .map(allowed -> new RiskDecision(allowed, "LEGACY_FALLBACK"));
                });
    }
}
