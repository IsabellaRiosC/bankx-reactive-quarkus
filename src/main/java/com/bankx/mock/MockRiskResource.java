package com.bankx.mock;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import java.math.BigDecimal;
import java.time.Duration;

@Path("/mock/risk")
public class MockRiskResource {
    @GET
    @Path("/allow")
    public Uni<Boolean> allow(@QueryParam("currency") String currency, @QueryParam("type") String type,
                              @QueryParam("amount") BigDecimal amount,
                              @QueryParam("fail") @DefaultValue("false") boolean fail,
                              @QueryParam("delayMs") @DefaultValue("0") long delayMs) {
        if (fail) {
            return Uni.createFrom().failure(new IllegalStateException("risk_down"));
        }
        boolean allowed = !("DEBIT".equalsIgnoreCase(type) && amount.compareTo(new BigDecimal("1200")) > 0);
        if (delayMs < 0) {
            throw new jakarta.ws.rs.BadRequestException("delayMs must not be negative");
        }
        Uni<Boolean> result = Uni.createFrom().item(allowed);
        return delayMs == 0 ? result : result.onItem().delayIt().by(Duration.ofMillis(delayMs));
    }
}
