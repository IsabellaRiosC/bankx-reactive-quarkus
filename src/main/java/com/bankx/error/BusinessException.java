package com.bankx.error;

public class BusinessException extends RuntimeException {
    public BusinessException(String code) {
        super(code);
    }
}
