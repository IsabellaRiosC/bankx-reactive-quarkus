package com.bankx.service;

import com.bankx.domain.Transaction;
import com.bankx.error.BusinessException;
import com.bankx.repo.LedgerRepository;
import com.bankx.risk.RiskClient;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.jboss.logging.Logger;

@ApplicationScoped
public class TransactionService {
    private static final Logger LOG = Logger.getLogger(TransactionService.class);
    @Inject LedgerRepository ledger;
    @Inject RiskClient risk;
    private final BroadcastProcessor<Transaction> events = BroadcastProcessor.create();

    public Uni<Transaction> create(String number, String rawType, BigDecimal amount, boolean fail, long delayMs) {
        String type = rawType.toUpperCase(Locale.ROOT);
        return ledger.findAccount(number)
                .onItem().ifNull().failWith(() -> new BusinessException("account_not_found"))
                .chain(account -> risk.isAllowed(account.currency(), type, amount, fail, delayMs)
                        .chain(decision -> {
                            if (!decision.allowed()) {
                                return Uni.createFrom().failure(new BusinessException("risk_rejected"));
                            }
                            if ("DEBIT".equals(type) && account.balance().compareTo(amount) < 0) {
                                return Uni.createFrom().failure(new BusinessException("insufficient_funds"));
                            }
                            BigDecimal balance = "DEBIT".equals(type)
                                    ? account.balance().subtract(amount) : account.balance().add(amount);
                            return ledger.updateBalance(account, balance)
                                    .chain(() -> ledger.saveTransaction(account.id(), type, amount, decision.source()));
                        }))
                .invoke(transaction -> {
                    LOG.infof("create_tx_ok account=%s type=%s amount=%s id=%s riskSource=%s",
                            number, type, amount, transaction.id(), transaction.riskSource());
                    publish(transaction);
                })
                .onFailure().invoke(error -> LOG.warnf("create_tx_error account=%s type=%s error=%s",
                        number, type, error.getMessage()));
    }

    private synchronized void publish(Transaction transaction) {
        events.onNext(transaction);
    }

    public Uni<List<Transaction>> byAccount(String number) {
        return ledger.findAccount(number)
                .onItem().ifNull().failWith(() -> new BusinessException("account_not_found"))
                .chain(account -> ledger.findTransactions(account.id()));
    }

    public Multi<Transaction> stream() {
        return events;
    }
}
