package com.bankx.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record Transaction(String id, String accountId, String type, BigDecimal amount,
                          Instant timestamp, String status, String reason, String riskSource) {
}
