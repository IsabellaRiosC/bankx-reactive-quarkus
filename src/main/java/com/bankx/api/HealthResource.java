package com.bankx.api;

import io.smallrye.health.SmallRyeHealth;
import io.smallrye.health.SmallRyeHealthReporter;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/actuator/health")
@Produces(MediaType.APPLICATION_JSON)
public class HealthResource {
    @Inject SmallRyeHealthReporter reporter;

    @GET
    public Uni<Response> health() {
        return reporter.getHealthAsync().map(this::response);
    }

    @GET
    @Path("/readiness")
    public Uni<Response> readiness() {
        return reporter.getReadinessAsync().map(this::response);
    }

    @GET
    @Path("/liveness")
    public Uni<Response> liveness() {
        return reporter.getLivenessAsync().map(this::response);
    }

    private Response response(SmallRyeHealth health) {
        return Response.status(health.isDown() ? 503 : 200).entity(health.getPayload().toString()).build();
    }
}
