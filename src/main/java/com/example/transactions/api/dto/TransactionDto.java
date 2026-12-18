package com.example.transactions.api.dto;

import com.example.transactions.domain.Category;
import com.example.transactions.domain.Transaction;
import com.example.transactions.domain.TransactionState;

/** Public representation of a transaction (amount as string, dates as epoch millis, Revolut-style). */
public record TransactionDto(
        String id,
        String amount,
        String currency,
        String description,
        Category category,
        TransactionState state,
        long createdDate,
        long updatedDate) {

    public static TransactionDto from(Transaction t) {
        return new TransactionDto(
                t.id.toString(),
                t.amount.toPlainString(),
                t.currency,
                t.description,
                t.category,
                t.state,
                t.createdDate,
                t.updatedDate);
    }
}
