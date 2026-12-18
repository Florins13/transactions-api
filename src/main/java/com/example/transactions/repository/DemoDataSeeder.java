package com.example.transactions.repository;

import com.example.transactions.domain.Category;
import com.example.transactions.domain.Transaction;
import com.example.transactions.domain.TransactionState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;

/** Inserts deterministic demo transactions the first time the app starts with an empty database. */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DemoDataSeeder.class);

    private record Sample(String description, Category category) {}

    private static final Sample[] SAMPLES = {
            new Sample("Guided Tour", Category.TRAVEL),
            new Sample("5 Star Hotel", Category.TRAVEL),
            new Sample("Airport Taxi", Category.TRANSPORT),
            new Sample("Metro Card Top-up", Category.TRANSPORT),
            new Sample("Cool Coffee Shop", Category.RESTAURANTS),
            new Sample("Sushi Bar", Category.RESTAURANTS),
            new Sample("Supermarket", Category.GROCERIES),
            new Sample("Farmers Market", Category.GROCERIES),
            new Sample("Shirt", Category.SHOPPING),
            new Sample("Wireless Headphones", Category.SHOPPING),
            new Sample("Cinema Tickets", Category.ENTERTAINMENT),
            new Sample("Videogames", Category.ENTERTAINMENT),
            new Sample("Electricity Bill", Category.BILLS),
            new Sample("Mobile Plan", Category.BILLS),
            new Sample("Pharmacy", Category.HEALTH),
            new Sample("Transfer to Savings", Category.TRANSFER),
            new Sample("Gift", Category.GENERAL),
    };
    private static final String[] CURRENCIES = {"GBP", "EUR", "USD", "SEK", "PLN", "AED", "AUD"};
    private static final TransactionState[] STATES = {
            TransactionState.COMPLETED, TransactionState.COMPLETED, TransactionState.COMPLETED,
            TransactionState.COMPLETED, TransactionState.PENDING, TransactionState.DECLINED,
            TransactionState.REVERTED
    };

    private final TransactionRepository repository;
    private final boolean enabled;

    public DemoDataSeeder(TransactionRepository repository,
                          @Value("${app.seed.enabled:true}") boolean enabled) {
        this.repository = repository;
        this.enabled = enabled;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled || repository.count() > 0) {
            return;
        }
        Random random = new Random(42);
        Instant now = Instant.now();
        int total = 40;
        for (int i = 0; i < total; i++) {
            Sample sample = SAMPLES[random.nextInt(SAMPLES.length)];
            Transaction t = new Transaction();
            t.id = UUID.randomUUID();
            t.amount = BigDecimal.valueOf(1 + random.nextDouble() * 999).setScale(2, RoundingMode.HALF_UP);
            t.currency = CURRENCIES[random.nextInt(CURRENCIES.length)];
            t.description = sample.description();
            t.category = sample.category();
            t.state = STATES[random.nextInt(STATES.length)];
            t.createdDate = now.minus(Duration.ofHours(i * 19L + random.nextInt(18))).toEpochMilli();
            t.updatedDate = t.createdDate;
            repository.save(t);
        }
        LOG.info("Seeded {} demo transactions", total);
    }
}
