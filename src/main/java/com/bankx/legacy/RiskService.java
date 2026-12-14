package com.bankx.legacy;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.jboss.logging.Logger;

@ApplicationScoped
public class RiskService {
    private static final Logger LOG = Logger.getLogger(RiskService.class);

    @Inject EntityManager entityManager;

    public void seed() {
        QuarkusTransaction.requiringNew().run(() -> {
            addRule("PEN", "1500");
            addRule("USD", "500");
        });
    }

    private void addRule(String currency, String limit) {
        RiskRule rule = new RiskRule();
        rule.currency = currency;
        rule.maxDebitPerTx = new BigDecimal(limit);
        entityManager.persist(rule);
    }

    public Uni<Boolean> isAllowed(String currency, String type, BigDecimal amount) {
        return Uni.createFrom().item(() -> QuarkusTransaction.requiringNew().call(() -> {
            var rules = entityManager.createQuery(
                    "from RiskRule where currency = :currency", RiskRule.class)
                    .setParameter("currency", currency).setMaxResults(1).getResultList();
            BigDecimal max = rules.isEmpty() ? BigDecimal.ZERO : rules.get(0).maxDebitPerTx;
            return !"DEBIT".equalsIgnoreCase(type) || amount.compareTo(max) <= 0;
        })).runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
                .onFailure().invoke(e -> LOG.error("legacy_risk_error", e));
    }
}
