package com.example.transactions.api;

import com.example.transactions.api.dto.CreateTransactionRequest;
import com.example.transactions.api.dto.PageResponse;
import com.example.transactions.api.dto.ReplaceTransactionRequest;
import com.example.transactions.api.dto.TransactionDto;
import com.example.transactions.api.dto.TransactionQuery;
import com.example.transactions.domain.Category;
import com.example.transactions.domain.Transaction;
import com.example.transactions.domain.TransactionState;
import com.example.transactions.error.ApiException;
import com.example.transactions.error.ProblemExceptionHandler;
import com.example.transactions.service.TransactionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@RestController
@RequestMapping(path = "/api/transactions", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Transactions")
public class TransactionController {

    static final String MERGE_PATCH_JSON = "application/merge-patch+json";
    static final String QUERY = "QUERY";
    static final String COLLECTION_METHODS = "GET, HEAD, POST, QUERY, OPTIONS";
    static final String ITEM_METHODS = "GET, HEAD, PUT, PATCH, DELETE, OPTIONS";

    private final TransactionService service;
    private final ObjectMapper objectMapper;
    private final ProblemExceptionHandler problems;

    public TransactionController(TransactionService service, ObjectMapper objectMapper,
                                 ProblemExceptionHandler problems) {
        this.service = service;
        this.objectMapper = objectMapper;
        this.problems = problems;
    }

    /** List with filtering, sorting and limit/offset pagination via query parameters. */
    @GetMapping
    public ResponseEntity<PageResponse<TransactionDto>> list(
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String minAmount,
            @RequestParam(required = false) String maxAmount,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset) throws InterruptedException {
        Thread.sleep(2000);
        TransactionQuery query = new TransactionQuery(
                blankToNull(currency),
                parseEnum("state", state, TransactionState.class),
                parseEnum("category", category, Category.class),
                parseLong("from", from),
                parseLong("to", to),
                blankToNull(minAmount),
                blankToNull(maxAmount),
                blankToNull(q),
                blankToNull(sort),
                parseInt("limit", limit),
                parseInt("offset", offset));
        PageResponse<TransactionDto> page = service.search(query);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(page.total()))
                .header(HttpHeaders.LINK, paginationLinks(page))
                .body(page);
    }

    /**
     * Same as GET list, but the criteria are sent as a JSON body (HTTP QUERY method). Spring has no
     * {@code RequestMethod.QUERY}, so this mapping matches any method not handled by a more specific
     * mapping: QUERY is served, a supported method with a wrong Content-Type gets 415, anything else 405.
     */
    @Hidden
    @RequestMapping
    public ResponseEntity<?> query(HttpServletRequest request) throws IOException, HttpMediaTypeNotSupportedException {
        if (!QUERY.equalsIgnoreCase(request.getMethod())) {
            return fallback(request, COLLECTION_METHODS);
        }
        String contentType = request.getContentType();
        if (contentType != null && !isJson(contentType)) {
            throw unsupportedMediaType(contentType);
        }
        TransactionQuery query = readOptionalBody(request.getInputStream(), TransactionQuery.class);
        PageResponse<TransactionDto> page = service.search(query);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(page.total()))
                .body(page);
    }

    /** 405/415 for item requests not matched by a more specific mapping. */
    @Hidden
    @RequestMapping("/{id}")
    public ResponseEntity<?> itemFallback(HttpServletRequest request) throws HttpMediaTypeNotSupportedException {
        return fallback(request, ITEM_METHODS);
    }

    private ResponseEntity<?> fallback(HttpServletRequest request, String allowed)
            throws HttpMediaTypeNotSupportedException {
        boolean supported = Arrays.stream(allowed.split(", "))
                .anyMatch(m -> !m.equals(QUERY) && m.equalsIgnoreCase(request.getMethod()));
        if (supported) {
            throw unsupportedMediaType(request.getContentType());
        }
        return problems.methodNotAllowed(request, allowed);
    }

    private static HttpMediaTypeNotSupportedException unsupportedMediaType(String contentType) {
        return new HttpMediaTypeNotSupportedException("Content-Type '" + contentType + "' is not supported");
    }

    @GetMapping("/{id}")
    public ResponseEntity<TransactionDto> get(@PathVariable String id,
                                              @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false)
                                              String ifNoneMatch) {
        Transaction t = service.get(id);
        String etag = etag(t);
        if (matchesAny(ifNoneMatch, etag)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        return ResponseEntity.ok().eTag(etag).body(TransactionDto.from(t));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TransactionDto> create(@RequestBody(required = false) CreateTransactionRequest request) {
        Transaction t = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(t.id).toUri();
        return ResponseEntity.created(location).eTag(etag(t)).body(TransactionDto.from(t));
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TransactionDto> replace(@PathVariable String id,
                                                  @RequestHeader(value = HttpHeaders.IF_MATCH, required = false)
                                                  String ifMatch,
                                                  @RequestBody(required = false) ReplaceTransactionRequest request) {
        return withEtag(service.replace(id, request, ifMatch));
    }

    @PatchMapping(path = "/{id}", consumes = {MERGE_PATCH_JSON, MediaType.APPLICATION_JSON_VALUE})
    public ResponseEntity<TransactionDto> patch(@PathVariable String id,
                                                @RequestHeader(value = HttpHeaders.IF_MATCH, required = false)
                                                String ifMatch,
                                                @RequestBody(required = false) JsonNode patch) {
        return withEtag(service.patch(id, patch, ifMatch));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id,
                                       @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch)
            throws InterruptedException {
        Thread.sleep(2000);
        service.delete(id, ifMatch);
        return ResponseEntity.noContent().build();
    }

    @RequestMapping(method = RequestMethod.OPTIONS)
    public ResponseEntity<Void> collectionOptions() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.ALLOW, COLLECTION_METHODS)
                .header("Accept-Query", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @RequestMapping(path = "/{id}", method = RequestMethod.OPTIONS)
    public ResponseEntity<Void> itemOptions(@PathVariable String id) {
        return ResponseEntity.noContent()
                .header(HttpHeaders.ALLOW, ITEM_METHODS)
                .header("Accept-Patch", MERGE_PATCH_JSON + ", " + MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    private static ResponseEntity<TransactionDto> withEtag(Transaction t) {
        return ResponseEntity.ok().eTag(etag(t)).body(TransactionDto.from(t));
    }

    private static String etag(Transaction t) {
        return "\"" + TransactionService.etagValue(t) + "\"";
    }

    /** If-None-Match evaluation (weak comparison, {@code *} matches any current representation). */
    private static boolean matchesAny(String header, String etag) {
        if (header == null || header.isBlank()) {
            return false;
        }
        if (header.trim().equals("*")) {
            return true;
        }
        for (String candidate : header.split(",")) {
            String tag = candidate.trim();
            if (tag.startsWith("W/")) {
                tag = tag.substring(2);
            }
            if (tag.equals(etag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isJson(String contentType) {
        try {
            return MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(contentType));
        } catch (InvalidMediaTypeException e) {
            return false;
        }
    }

    private <T> T readOptionalBody(InputStream in, Class<T> type) throws IOException {
        PushbackInputStream body = new PushbackInputStream(in);
        int first = body.read();
        if (first == -1) {
            return null;
        }
        body.unread(first);
        return objectMapper.readValue(body, type);
    }

    private static String paginationLinks(PageResponse<?> page) {
        int limit = page.limit();
        int offset = page.offset();
        long lastOffset = page.total() == 0 ? 0 : ((page.total() - 1) / limit) * limit;
        List<String> links = new ArrayList<>();
        links.add(link(0, limit, "first"));
        if (offset > 0) {
            links.add(link(Math.max(0, offset - limit), limit, "prev"));
        }
        if (offset + limit < page.total()) {
            links.add(link(offset + limit, limit, "next"));
        }
        links.add(link(lastOffset, limit, "last"));
        return String.join(", ", links);
    }

    private static String link(long offset, int limit, String rel) {
        String uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .replaceQueryParam("offset", offset)
                .replaceQueryParam("limit", limit)
                .build().toUriString();
        return "<" + uri + ">; rel=\"" + rel + "\"";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static <E extends Enum<E>> E parseEnum(String name, String value, Class<E> type) {
        String v = blankToNull(value);
        if (v == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, v.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(name, "must be one of " + Arrays.stream(type.getEnumConstants())
                    .map(Enum::name).collect(Collectors.joining(", ")));
        }
    }

    private static Long parseLong(String name, String value) {
        String v = blankToNull(value);
        if (v == null) {
            return null;
        }
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            throw ApiException.badRequest(name, "must be an integer (epoch milliseconds)");
        }
    }

    private static Integer parseInt(String name, String value) {
        String v = blankToNull(value);
        if (v == null) {
            return null;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw ApiException.badRequest(name, "must be an integer");
        }
    }
}
