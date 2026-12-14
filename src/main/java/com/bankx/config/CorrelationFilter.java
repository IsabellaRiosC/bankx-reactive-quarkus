package com.bankx.config;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.MediaType;
import java.util.Map;
import java.util.UUID;
import org.jboss.logging.Logger;
import org.jboss.logging.MDC;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

public class CorrelationFilter {
    private static final String HEADER = "X-Correlation-Id";
    private static final Logger LOG = Logger.getLogger(CorrelationFilter.class);

    @ServerRequestFilter(preMatching = true)
    public void request(ContainerRequestContext request) {
        String correlation = request.getHeaderString(HEADER);
        if (correlation == null) {
            correlation = UUID.randomUUID().toString();
        }
        request.setProperty("corrId", correlation);
        MDC.put("corrId", correlation);
    }

    @ServerResponseFilter
    public void response(ContainerRequestContext request, ContainerResponseContext response) {
        response.getHeaders().putSingle(HEADER, request.getProperty("corrId"));
        if (response.getStatus() == 400 && !response.hasEntity()) {
            LOG.warn("validation_error: malformed or missing request input");
            response.setEntity(Map.of("error", "validation_error"), null, MediaType.APPLICATION_JSON_TYPE);
        }
        MDC.remove("corrId");
    }
}
