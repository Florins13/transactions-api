package com.example.transactions.api.dto;

import com.example.transactions.domain.Category;
import com.example.transactions.domain.TransactionState;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body for POST. {@code state} is optional and defaults to PENDING. */
public record CreateTransactionRequest(
        @NotBlank @Pattern(regexp = ValidationPatterns.AMOUNT, message = ValidationPatterns.AMOUNT_MESSAGE) String amount,
        @NotBlank @Pattern(regexp = ValidationPatterns.CURRENCY, message = ValidationPatterns.CURRENCY_MESSAGE) String currency,
        @NotBlank @Size(max = 255) String description,
        @NotNull Category category,
        TransactionState state) {
}
