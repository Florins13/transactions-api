package com.example.transactions.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    public UUID id;

    @Column(nullable = false, precision = 19, scale = 2)
    public BigDecimal amount;

    @Column(nullable = false, length = 3)
    public String currency;

    @Column(nullable = false)
    public String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    public Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    public TransactionState state;

    /** Epoch milliseconds. */
    @Column(name = "created_date", nullable = false)
    public long createdDate;

    /** Epoch milliseconds. */
    @Column(name = "updated_date", nullable = false)
    public long updatedDate;

    /** Optimistic-locking version, exposed to clients as the ETag. */
    @Version
    public Long version;
}
