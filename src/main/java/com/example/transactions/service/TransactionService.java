package com.example.transactions.service;

import com.example.transactions.api.dto.CreateTransactionRequest;
import com.example.transactions.api.dto.PageResponse;
import com.example.transactions.api.dto.ReplaceTransactionRequest;
import com.example.transactions.api.dto.TransactionDto;
import com.example.transactions.api.dto.TransactionQuery;
import com.example.transactions.domain.Transaction;
import com.example.transactions.domain.TransactionState;
import com.example.transactions.error.ApiException;
import com.example.transactions.repository.TransactionRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TransactionService {

    private static final Set<String> WRITABLE_FIELDS = Set.of("amount", "currency", "description", "category", "state");
    private static final Set<String> READ_ONLY_FIELDS = Set.of("id", "createdDate", "updatedDate");
    private static final Set<String> ISO_CURRENCIES = Currency.getAvailableCurrencies().stream()
            .map(Currency::getCurrencyCode).collect(Collectors.toUnmodifiableSet());

    private final TransactionRepository repository;
    private final EntityManager entityManager;
    private final Validator validator;
    private final ObjectMapper objectMapper;

    public TransactionService(TransactionRepository repository, EntityManager entityManager,
                              Validator validator, ObjectMapper objectMapper) {
        this.repository = repository;
        this.entityManager = entityManager;
        this.validator = validator;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionDto> search(TransactionQuery query) {
        TransactionQuery q = query == null ? TransactionQuery.empty() : query;
        validate(q);
        if (q.from() != null && q.to() != null && q.from() > q.to()) {
            throw ApiException.badRequest("from", "must be less than or equal to 'to'");
        }

        StringBuilder where = new StringBuilder("1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (q.currency() != null) {
            where.append(" and t.currency = :currency");
            params.put("currency", q.currency());
        }
        if (q.state() != null) {
            where.append(" and t.state = :state");
            params.put("state", q.state());
        }
        if (q.category() != null) {
            where.append(" and t.category = :category");
            params.put("category", q.category());
        }
        if (q.from() != null) {
            where.append(" and t.createdDate >= :from");
            params.put("from", q.from());
        }
        if (q.to() != null) {
            where.append(" and t.createdDate < :to");
            params.put("to", q.to());
        }
        if (q.minAmount() != null) {
            where.append(" and t.amount >= :minAmount");
            params.put("minAmount", new BigDecimal(q.minAmount()));
        }
        if (q.maxAmount() != null) {
            where.append(" and t.amount <= :maxAmount");
            params.put("maxAmount", new BigDecimal(q.maxAmount()));
        }
        if (q.q() != null && !q.q().isBlank()) {
            where.append(" and lower(t.description) like :q");
            params.put("q", "%" + q.q().trim().toLowerCase() + "%");
        }

        // The sort field is whitelisted by the @Pattern on TransactionQuery.sort
        String sort = q.sortOrDefault();
        boolean descending = sort.startsWith("-");
        String field = descending ? sort.substring(1) : sort;
        String orderBy = " order by t." + field + (descending ? " desc" : " asc") + ", t.id asc";

        int limit = q.limitOrDefault();
        int offset = q.offsetOrDefault();

        TypedQuery<Long> countQuery = entityManager.createQuery(
                "select count(t) from Transaction t where " + where, Long.class);
        TypedQuery<Transaction> listQuery = entityManager.createQuery(
                "select t from Transaction t where " + where + orderBy, Transaction.class);
        params.forEach((name, value) -> {
            countQuery.setParameter(name, value);
            listQuery.setParameter(name, value);
        });
        long total = countQuery.getSingleResult();
        var items = listQuery.setFirstResult(offset).setMaxResults(limit).getResultList().stream()
                .map(TransactionDto::from)
                .toList();
        return new PageResponse<>(items, total, limit, offset);
    }

    @Transactional(readOnly = true)
    public Transaction get(String id) {
        return findOrThrow(id);
    }

    @Transactional
    public Transaction create(CreateTransactionRequest request) {
        requireBody(request);
        validate(request);
        validateCurrency(request.currency());
        long now = System.currentTimeMillis();
        Transaction t = new Transaction();
        t.id = UUID.randomUUID();
        t.amount = new BigDecimal(request.amount()).setScale(2);
        t.currency = request.currency();
        t.description = request.description().trim();
        t.category = request.category();
        t.state = request.state() == null ? TransactionState.PENDING : request.state();
        t.createdDate = now;
        t.updatedDate = now;
        return repository.saveAndFlush(t);
    }

    @Transactional
    public Transaction replace(String id, ReplaceTransactionRequest request, String ifMatch) {
        requireBody(request);
        Transaction t = findOrThrow(id);
        checkIfMatch(t, ifMatch);
        validate(request);
        validateCurrency(request.currency());
        apply(t, request);
        return t;
    }

    /** Applies a JSON Merge Patch (RFC 7396). Read-only fields are ignored, unknown fields are rejected. */
    @Transactional
    public Transaction patch(String id, JsonNode patch, String ifMatch) {
        if (patch == null || !patch.isObject()) {
            throw new ApiException(400, "Bad Request", "The patch document must be a JSON object");
        }
        Transaction t = findOrThrow(id);
        checkIfMatch(t, ifMatch);

        ReplaceTransactionRequest current = toRequest(t);
        ObjectNode merged = objectMapper.valueToTree(current);
        for (Map.Entry<String, JsonNode> entry : patch.properties()) {
            String name = entry.getKey();
            if (WRITABLE_FIELDS.contains(name)) {
                merged.set(name, entry.getValue());
            } else if (!READ_ONLY_FIELDS.contains(name)) {
                throw ApiException.badRequest(name, "is not a known field");
            }
        }
        ReplaceTransactionRequest request;
        try {
            request = objectMapper.treeToValue(merged, ReplaceTransactionRequest.class);
        } catch (InvalidFormatException e) {
            String field = e.getPath().isEmpty() ? "body" : e.getPath().get(0).getFieldName();
            String message = e.getTargetType() != null && e.getTargetType().isEnum()
                    ? "must be one of " + Arrays.stream(e.getTargetType().getEnumConstants())
                    .map(Object::toString).collect(Collectors.joining(", "))
                    : "has an invalid value";
            throw ApiException.badRequest(field, message);
        } catch (JsonProcessingException e) {
            throw new ApiException(400, "Bad Request", "The patch document is invalid");
        }
        validate(request);
        validateCurrency(request.currency());
        if (!request.equals(current)) {
            apply(t, request);
        }
        return t;
    }

    @Transactional
    public void delete(String id, String ifMatch) {
        Transaction t = findOrThrow(id);
        checkIfMatch(t, ifMatch);
        repository.delete(t);
        repository.flush();
    }

    public static String etagValue(Transaction t) {
        return String.valueOf(t.version);
    }

    private void apply(Transaction t, ReplaceTransactionRequest request) {
        t.amount = new BigDecimal(request.amount()).setScale(2);
        t.currency = request.currency();
        t.description = request.description().trim();
        t.category = request.category();
        t.state = request.state();
        t.updatedDate = System.currentTimeMillis();
        repository.flush();
    }

    private static ReplaceTransactionRequest toRequest(Transaction t) {
        return new ReplaceTransactionRequest(t.amount.toPlainString(), t.currency, t.description, t.category, t.state);
    }

    private Transaction findOrThrow(String id) {
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw ApiException.notFound(id);
        }
        return repository.findById(uuid).orElseThrow(() -> ApiException.notFound(id));
    }

    /** Optional optimistic concurrency: when If-Match is sent it must match the current ETag. */
    private static void checkIfMatch(Transaction t, String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank() || ifMatch.trim().equals("*")) {
            return;
        }
        String current = "\"" + etagValue(t) + "\"";
        for (String candidate : ifMatch.split(",")) {
            String tag = candidate.trim();
            if (tag.startsWith("W/")) {
                tag = tag.substring(2);
            }
            if (tag.equals(current)) {
                return;
            }
        }
        throw ApiException.preconditionFailed();
    }

    private static void requireBody(Object body) {
        if (body == null) {
            throw new ApiException(400, "Bad Request", "A JSON request body is required");
        }
    }

    private static void validateCurrency(String currency) {
        if (!ISO_CURRENCIES.contains(currency)) {
            throw ApiException.badRequest("currency", "is not a known ISO 4217 currency code");
        }
    }

    private void validate(Object bean) {
        Set<ConstraintViolation<Object>> violations = validator.validate(bean);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }
}
