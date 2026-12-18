package com.example.transactions.api.dto;

public record UserDto(
        String id,
        long createdDate,
        String firstName,
        String lastName,
        String state,
        String iban,
        String bankName,
        String sortCode,
        String accountNumber,
        String address,
        String currency) {
}
