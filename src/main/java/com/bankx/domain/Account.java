package com.bankx.domain;

import java.math.BigDecimal;

public record Account(String id, String number, String holderName, String currency, BigDecimal balance, Object mongoId) {
}
