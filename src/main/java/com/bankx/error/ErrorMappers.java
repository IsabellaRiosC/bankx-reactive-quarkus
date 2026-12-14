package com.bankx.error;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.Map;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

public class ErrorMappers {
    private static final Logger LOG = Logger.getLogger(ErrorMappers.class);

    @ServerExceptionMapper
    public Response business(BusinessException error) {
        return Response.status(400).entity(Map.of("error", error.getMessage())).build();
    }

    @ServerExceptionMapper
    public Response validation(ConstraintViolationException error) {
        LOG.warn("validation_error", error);
        return Response.status(400).entity(Map.of("error", "validation_error")).build();
    }

    @ServerExceptionMapper
    public Response badRequest(BadRequestException error) {
        LOG.warn("validation_error", error);
        return Response.status(400).entity(Map.of("error", "validation_error")).build();
    }

    @ServerExceptionMapper
    public Response malformedJson(JsonProcessingException error) {
        LOG.warn("validation_error", error);
        return Response.status(400).entity(Map.of("error", "validation_error")).build();
    }

    @ServerExceptionMapper
    public Response mismatchedJson(MismatchedInputException error) {
        return malformedJson(error);
    }

    @ServerExceptionMapper
    public Response unexpected(Exception error) {
        if (error instanceof WebApplicationException webError) {
            return webError.getResponse();
        }
        LOG.error("internal_error", error);
        return Response.serverError().entity(Map.of("error", "internal_error")).build();
    }
}
