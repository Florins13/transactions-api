package com.example.transactions.api.dto;

import com.example.transactions.domain.Category;
import com.example.transactions.domain.TransactionState;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * Filtering, sorting and paging criteria. Used as query parameters for GET
 * and as the JSON body for the QUERY method.
 */
public record TransactionQuery(
        @Pattern(regexp = ValidationPatterns.CURRENCY, message = ValidationPatterns.CURRENCY_MESSAGE) String currency,
        TransactionState state,
        Category category,
        /* createdDate >= from (epoch millis) */ Long from,
        /* createdDate < to (epoch millis) */ Long to,
        @Pattern(regexp = ValidationPatterns.AMOUNT, message = ValidationPatterns.AMOUNT_MESSAGE) String minAmount,
        @Pattern(regexp = ValidationPatterns.AMOUNT, message = ValidationPatterns.AMOUNT_MESSAGE) String maxAmount,
        /* case-insensitive search in description */ String q,
        @Pattern(regexp = "^-?(createdDate|updatedDate|amount|currency|description|category|state)$",
                message = "must be one of createdDate, updatedDate, amount, currency, description, category, state; prefix with '-' for descending")
        String sort,
        @Min(1) @Max(100) Integer limit,
        @Min(0) Integer offset) {

    public static final int DEFAULT_LIMIT = 20;
    public static final String DEFAULT_SORT = "-createdDate";

    public static TransactionQuery empty() {
        return new TransactionQuery(null, null, null, null, null, null, null, null, null, null, null);
    }

    public int limitOrDefault() {
        return limit == null ? DEFAULT_LIMIT : limit;
    }

    public int offsetOrDefault() {
        return offset == null ? 0 : offset;
    }

    public String sortOrDefault() {
        return sort == null || sort.isBlank() ? DEFAULT_SORT : sort;
    }
}
