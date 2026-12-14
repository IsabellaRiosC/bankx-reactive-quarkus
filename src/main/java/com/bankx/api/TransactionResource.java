package com.bankx.api;

import com.bankx.domain.Transaction;
import com.bankx.error.BusinessException;
import com.bankx.service.TransactionService;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;
import java.util.List;
import org.jboss.resteasy.reactive.RestStreamElementType;

@Path("/api")
public class TransactionResource {
    @Inject TransactionService service;

    @POST
    @Path("/transactions")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<Response> create(@NotNull @Valid CreateTxRequest request,
            @HeaderParam("X-Risk-Fail") @DefaultValue("false") boolean fail,
            @HeaderParam("X-Risk-DelayMs") @DefaultValue("0") long delayMs) {
        if (delayMs < 0) {
            throw new BusinessException("validation_error");
        }
        return service.create(request.accountNumber(), request.type(), request.amount(), fail, delayMs)
                .map(tx -> Response.status(Response.Status.CREATED).entity(tx).build());
    }

    @GET
    @Path("/transactions")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<List<Transaction>> list(@QueryParam("accountNumber") @NotNull String accountNumber) {
        return service.byAccount(accountNumber);
    }

    @GET
    @Path("/stream/transactions")
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @RestStreamElementType(MediaType.APPLICATION_JSON)
    public Multi<OutboundSseEvent> stream(@Context Sse sse) {
        return service.stream().map(tx -> sse.newEventBuilder().name("transaction")
                .mediaType(MediaType.APPLICATION_JSON_TYPE).data(Transaction.class, tx).build());
    }
}
