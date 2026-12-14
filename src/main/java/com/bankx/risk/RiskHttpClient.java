package com.bankx.risk;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import java.math.BigDecimal;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@Path("/allow")
@RegisterRestClient(configKey = "risk")
public interface RiskHttpClient {
    @GET
    Uni<Boolean> allow(@QueryParam("currency") String currency, @QueryParam("type") String type,
                       @QueryParam("amount") BigDecimal amount, @QueryParam("fail") boolean fail,
                       @QueryParam("delayMs") long delayMs);
}
