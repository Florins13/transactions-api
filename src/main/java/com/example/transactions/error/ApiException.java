package com.example.transactions.error;

import java.util.List;

/** Business/HTTP error rendered as an RFC 9457 Problem Details response. */
public class ApiException extends RuntimeException {

    private final int status;
    private final String title;
    private final List<Problem.FieldError> errors;

    public ApiException(int status, String title, String detail) {
        this(status, title, detail, null);
    }

    public ApiException(int status, String title, String detail, List<Problem.FieldError> errors) {
        super(detail);
        this.status = status;
        this.title = title;
        this.errors = errors;
    }

    public static ApiException notFound(String id) {
        return new ApiException(404, "Not Found", "Transaction '" + id + "' was not found");
    }

    public static ApiException badRequest(String field, String message) {
        return new ApiException(400, "Bad Request", "The request is invalid",
                List.of(new Problem.FieldError(field, message)));
    }

    public static ApiException preconditionFailed() {
        return new ApiException(412, "Precondition Failed",
                "The resource has been modified (If-Match does not match the current ETag). Fetch it again and retry.");
    }

    public int status() {
        return status;
    }

    public String title() {
        return title;
    }

    public List<Problem.FieldError> errors() {
        return errors;
    }
}
