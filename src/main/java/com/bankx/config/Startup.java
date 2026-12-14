package com.bankx.config;

import com.bankx.legacy.RiskService;
import com.bankx.repo.LedgerRepository;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class Startup {
    @Inject RiskService riskService;
    @Inject LedgerRepository ledger;
    @ConfigProperty(name = "bankx.seed-accounts") boolean seedAccounts;

    void start(@Observes StartupEvent event) {
        riskService.seed();
        if (seedAccounts) {
            ledger.initialize().await().atMost(Duration.ofSeconds(30));
        }
    }
}
