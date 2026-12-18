package com.example.transactions.api.dto;

final class ValidationPatterns {
    static final String AMOUNT = "^-?\\d{1,15}(\\.\\d{1,2})?$";
    static final String AMOUNT_MESSAGE = "must be a decimal string with up to 2 fraction digits, e.g. \"12.50\"";
    static final String CURRENCY = "^[A-Z]{3}$";
    static final String CURRENCY_MESSAGE = "must be an ISO 4217 code, e.g. \"EUR\"";

    private ValidationPatterns() {
    }
}
