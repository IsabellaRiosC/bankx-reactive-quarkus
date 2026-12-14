package com.bankx.repo;

import com.bankx.domain.Account;
import com.bankx.domain.Transaction;
import com.mongodb.ConnectionString;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.UpdateOptions;
import io.quarkus.mongodb.FindOptions;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class LedgerRepository {
    private static final Logger LOG = Logger.getLogger(LedgerRepository.class);
    @Inject ReactiveMongoClient client;
    @ConfigProperty(name = "quarkus.mongodb.connection-string") String connectionString;

    private ReactiveMongoCollection<Document> collection(String name) {
        String database = new ConnectionString(connectionString).getDatabase();
        return client.getDatabase(database == null ? "bankx" : database).getCollection(name);
    }

    public Uni<Account> findAccount(String number) {
        return collection("accounts").find(new Document("number", number)).collect().first()
                .map(doc -> doc == null ? null : new Account(id(doc), doc.getString("number"),
                        doc.getString("holderName"), doc.getString("currency"), decimal(doc.get("balance")),
                        doc.get("_id")));
    }

    public Uni<Void> updateBalance(Account account, BigDecimal balance) {
        return collection("accounts").updateOne(new Document("_id", account.mongoId()),
                new Document("$set", new Document("balance", balance.toPlainString())))
                .onItem().transform(result -> {
                    if (result.getMatchedCount() != 1) {
                        throw new IllegalStateException("account_update_failed");
                    }
                    return null;
                });
    }

    public Uni<Transaction> saveTransaction(String accountId, String type, BigDecimal amount, String riskSource) {
        ObjectId id = new ObjectId();
        Instant timestamp = Instant.now();
        Document doc = new Document("_id", id).append("accountId", accountId).append("type", type)
                .append("amount", amount.toPlainString()).append("timestamp", Date.from(timestamp))
                .append("status", "OK").append("riskSource", riskSource);
        return collection("transactions").insertOne(doc)
                .replaceWith(new Transaction(id.toHexString(), accountId, type, amount, timestamp, "OK", null, riskSource));
    }

    public Uni<List<Transaction>> findTransactions(String accountId) {
        return collection("transactions").find(new Document("accountId", accountId),
                        new FindOptions().sort(new Document("timestamp", -1))).collect().asList()
                .map(docs -> docs.stream().map(doc -> new Transaction(id(doc), doc.getString("accountId"),
                        doc.getString("type"), decimal(doc.get("amount")), doc.getDate("timestamp").toInstant(),
                        doc.getString("status"), doc.getString("reason"), doc.getString("riskSource"))).toList());
    }

    public Uni<Void> initialize() {
        return ensureIndex("accountId")
                .chain(() -> ensureIndex("timestamp"))
                .chain(() -> seedAccount("001-0001", "Pedro Campos", "2000"))
                .chain(() -> seedAccount("001-0002", "Karla Fuentes", "1800"))
				.chain(() -> seedAccount("001-0003", "Angela Gonzales", "1800"))
				.chain(() -> seedAccount("001-0004", "Antonio Vargas", "700"))
                .replaceWithVoid();
    }

    // Un fallo al crear un indice no debe tumbar el arranque del pod: se registra y se sigue.
    private Uni<Void> ensureIndex(String field) {
        return collection("transactions").createIndex(Indexes.ascending(field))
                .replaceWithVoid()
                .onFailure().invoke(e -> LOG.warnf("index_creation_failed field=%s error=%s", field, e.getMessage()))
                .onFailure().recoverWithNull();
    }

    private Uni<?> seedAccount(String number, String name, String balance) {
        Document data = new Document("number", number).append("holderName", name)
                .append("currency", "PEN").append("balance", balance);
        return collection("accounts").updateOne(new Document("number", number),
                new Document("$setOnInsert", data), new UpdateOptions().upsert(true));
    }

    private static String id(Document doc) {
        return doc.get("_id").toString();
    }

    private static BigDecimal decimal(Object value) {
        if (value instanceof Decimal128 decimal) {
            return decimal.bigDecimalValue();
        }
        return new BigDecimal(value.toString());
    }
}
