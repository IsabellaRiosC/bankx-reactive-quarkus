package com.bankx;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import com.bankx.legacy.RiskService;
import com.bankx.repo.LedgerRepository;
import io.smallrye.faulttolerance.api.CircuitBreakerMaintenance;
import io.smallrye.faulttolerance.api.CircuitBreakerState;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

@QuarkusTest
@QuarkusTestResource(MongoTestResource.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TransactionResourceTest {
    @Inject ReactiveMongoClient mongo;
    @Inject RiskService risk;
    @Inject LedgerRepository ledger;

    @BeforeEach
    void resetBalances() {
        CircuitBreakerMaintenance.get().resetAll();
        var accounts = mongo.getDatabase("bankx").getCollection("accounts");
        accounts.updateOne(new Document("number", "001-0001"),
                new Document("$set", new Document("balance", "2000"))).await().atMost(Duration.ofSeconds(5));
        accounts.updateOne(new Document("number", "001-0002"),
                new Document("$set", new Document("balance", "800"))).await().atMost(Duration.ofSeconds(5));
    }

    @Test
    @Order(1)
    void createsAndListsTransactionsWithRemoteRisk() {
        given().contentType("application/json").header("X-Correlation-Id", "test-123")
                .body("""
                        {"accountNumber":"001-0001","type":"debit","amount":100}
                        """)
                .when().post("/api/transactions")
                .then().statusCode(201).header("X-Correlation-Id", "test-123")
                .body("id", notNullValue()).body("status", equalTo("OK"))
                .body("type", equalTo("DEBIT")).body("riskSource", equalTo("REMOTE"));

        given().queryParam("accountNumber", "001-0001").when().get("/api/transactions")
                .then().statusCode(200).header("X-Correlation-Id", notNullValue())
                .body("[0].amount", equalTo(100));
    }

    @Test
    @Order(2)
    void reportsBusinessAndValidationErrors() {
        post("001-9999", "DEBIT", 10).statusCode(400).body("error", equalTo("account_not_found"));
        post("001-0001", "DEBIT", 1300).statusCode(400).body("error", equalTo("risk_rejected"));
        post("001-0002", "DEBIT", 1000).statusCode(400).body("error", equalTo("insufficient_funds"));
        post("001-0001", "TRANSFER", 10).statusCode(400).body("error", equalTo("validation_error"));
        post("001-0001", "CREDIT", -1).statusCode(400).body("error", equalTo("validation_error"));
        given().when().get("/api/transactions").then().statusCode(400)
                .body("error", equalTo("validation_error"));
        given().contentType("application/json").body("{").when().post("/api/transactions")
                .then().statusCode(400).body("error", equalTo("validation_error"));
    }

    @Test
    @Order(5)
    void usesLegacyRiskOnRemoteFailure() {
        given().contentType("application/json").header("X-Risk-Fail", "true")
                .body("""
                        {"accountNumber":"001-0001","type":"DEBIT","amount":100}
                        """)
                .when().post("/api/transactions").then().statusCode(201)
                .body("riskSource", equalTo("LEGACY_FALLBACK"));
    }

    @Test
    @Order(4)
    void usesLegacyRiskOnTimeout() {
        long start = System.nanoTime();
        given().contentType("application/json").header("X-Risk-DelayMs", "1500")
                .body("""
                        {"accountNumber":"001-0001","type":"DEBIT","amount":100}
                        """)
                .when().post("/api/transactions").then().statusCode(201)
                .body("riskSource", equalTo("LEGACY_FALLBACK"));
        org.junit.jupiter.api.Assertions.assertTrue(Duration.ofNanos(System.nanoTime() - start).toMillis() >= 900,
                "The timeout test must call the delayed remote service, not an already-open circuit");
    }

    @Test
    @Order(3)
    void streamsNamedTransactionEvents() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:8081/api/stream/transactions"))
                .header("Accept", "text/event-stream").build();
        var future = client.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream());
        Thread.sleep(500);
        post("001-0001", "CREDIT", 10).statusCode(201);
        var response = future.get(10, TimeUnit.SECONDS);
        org.junit.jupiter.api.Assertions.assertEquals(200, response.statusCode());
        org.junit.jupiter.api.Assertions.assertTrue(response.headers().firstValue("Content-Type").orElse("")
                .startsWith("text/event-stream"));
        try (var reader = new BufferedReader(new InputStreamReader(response.body()))) {
            StringBuilder event = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                event.append(line);
            }
            org.junit.jupiter.api.Assertions.assertTrue(event.toString().contains("event:transaction"), event.toString());
            org.junit.jupiter.api.Assertions.assertTrue(event.toString().contains("\"type\":\"CREDIT\""), event.toString());
        }
    }

    @Test
    @Order(6)
    void opensCircuitAfterRepeatedRemoteFailures() {
        for (int i = 0; i < 2; i++) {
            given().contentType("application/json").header("X-Risk-Fail", "true")
                    .body("""
                            {"accountNumber":"001-0001","type":"CREDIT","amount":10}
                            """)
                    .when().post("/api/transactions").then().statusCode(201)
                    .body("riskSource", equalTo("LEGACY_FALLBACK"));
        }
        org.junit.jupiter.api.Assertions.assertEquals(CircuitBreakerState.OPEN,
                CircuitBreakerMaintenance.get().currentState("riskClient"));
        post("001-0001", "CREDIT", 10).statusCode(201).body("riskSource", equalTo("LEGACY_FALLBACK"));
    }

    @Test
    @Order(7)
    void preservesExistingBalancesOnInitialization() {
        var accounts = mongo.getDatabase("bankx").getCollection("accounts");
        accounts.updateOne(new Document("number", "001-0001"),
                new Document("$set", new Document("balance", "1234"))).await().atMost(Duration.ofSeconds(5));
        ledger.initialize().await().atMost(Duration.ofSeconds(5));
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("1234"),
                ledger.findAccount("001-0001").await().atMost(Duration.ofSeconds(5)).balance());
    }

    @Test
    @Order(8)
    void readsSpringMongoDocumentsAndUpdatesStringIds() {
        String id = "0123456789abcdef01234567";
        var db = mongo.getDatabase("bankx");
        db.getCollection("accounts").insertOne(new Document("_id", id)
                .append("number", "legacy-account").append("holderName", "Legacy")
                .append("currency", "PEN").append("balance", new Decimal128(new BigDecimal("100.50"))))
                .await().atMost(Duration.ofSeconds(5));
        db.getCollection("transactions").insertOne(new Document("_id", new ObjectId())
                .append("accountId", id).append("type", "CREDIT").append("amount", "12.34")
                .append("timestamp", new Date()).append("status", "OK").append("riskSource", "REMOTE"))
                .await().atMost(Duration.ofSeconds(5));
        var account = ledger.findAccount("legacy-account").await().atMost(Duration.ofSeconds(5));
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("100.50"), account.balance());
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("12.34"),
                ledger.findTransactions(id).await().atMost(Duration.ofSeconds(5)).get(0).amount());
        ledger.updateBalance(account, new BigDecimal("99.50")).await().atMost(Duration.ofSeconds(5));
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("99.50"),
                ledger.findAccount("legacy-account").await().atMost(Duration.ofSeconds(5)).balance());
    }

    @Test
    @Order(9)
    void evaluatesLegacyRulesAndReportsHealth() {
        org.junit.jupiter.api.Assertions.assertTrue(
                risk.isAllowed("PEN", "DEBIT", new BigDecimal("100")).await().indefinitely());
        org.junit.jupiter.api.Assertions.assertFalse(
                risk.isAllowed("PEN", "DEBIT", new BigDecimal("5000")).await().indefinitely());
        given().when().get("/actuator/health").then().statusCode(200).body("status", equalTo("UP"));
        given().when().get("/actuator/health/readiness").then().statusCode(200).body("status", equalTo("UP"));
        given().when().get("/actuator/health/liveness").then().statusCode(200).body("status", equalTo("UP"));
    }

    private io.restassured.response.ValidatableResponse post(String account, String type, int amount) {
        return given().contentType("application/json")
                .body(new Document("accountNumber", account).append("type", type).append("amount", amount))
                .when().post("/api/transactions").then();
    }
}
