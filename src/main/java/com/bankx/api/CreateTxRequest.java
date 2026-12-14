package com.bankx.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record CreateTxRequest(
        @NotBlank String accountNumber,
        @NotBlank @Pattern(regexp = "(?i)DEBIT|CREDIT") String type,
        @NotNull @DecimalMin("0.01") BigDecimal amount) {
}
