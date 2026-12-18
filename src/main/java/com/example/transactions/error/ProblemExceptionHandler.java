package com.example.transactions.error;

import com.example.transactions.tracing.TraceContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import org.hibernate.StaleObjectStateException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Maps every error to {@code application/problem+json}. */
@RestControllerAdvice
public class ProblemExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ProblemExceptionHandler.class);
    private static final MediaType PROBLEM_JSON = MediaType.parseMediaType(Problem.MEDIA_TYPE);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Problem> api(ApiException e, HttpServletRequest request) {
        return build(e.status(), e.title(), e.getMessage(), request, e.errors());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Problem> validation(ConstraintViolationException e, HttpServletRequest request) {
        return build(400, "Bad Request", "The request is invalid", request, toFieldErrors(e));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Problem> notReadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        if (e.getCause() instanceof JsonProcessingException jackson) {
            return json(jackson, request);
        }
        return build(400, "Bad Request", "The request could not be parsed (check that the body is valid JSON)",
                request, null);
    }

    @ExceptionHandler(JsonProcessingException.class)
    public ResponseEntity<Problem> json(JsonProcessingException e, HttpServletRequest request) {
        if (e instanceof InvalidFormatException invalid) {
            String message = "has an invalid value";
            if (invalid.getTargetType() != null && invalid.getTargetType().isEnum()) {
                message = "must be one of " + Arrays.stream(invalid.getTargetType().getEnumConstants())
                        .map(Object::toString).collect(Collectors.joining(", "));
            }
            return build(400, "Bad Request", "The request body is invalid", request,
                    List.of(new Problem.FieldError(fieldPath(invalid), message)));
        }
        if (e instanceof MismatchedInputException mismatched) {
            String field = fieldPath(mismatched);
            return build(400, "Bad Request", "The request body is invalid", request,
                    field.isEmpty() ? null : List.of(new Problem.FieldError(field, "has an invalid type")));
        }
        return build(400, "Bad Request", "The request body is not valid JSON", request, null);
    }

    @ExceptionHandler({OptimisticLockException.class, StaleObjectStateException.class,
            OptimisticLockingFailureException.class})
    public ResponseEntity<Problem> concurrentModification(Exception e, HttpServletRequest request) {
        return build(412, "Precondition Failed",
                "The resource was modified concurrently. Fetch it again and retry.", request, null);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<Problem> notFound(Exception e, HttpServletRequest request) {
        return build(404, "Not Found", "No resource matches '" + path(request) + "'", request, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Problem> methodNotAllowed(HttpRequestMethodNotSupportedException e,
                                                    HttpServletRequest request) {
        String[] supported = e.getSupportedMethods();
        return methodNotAllowed(request, supported == null ? null : String.join(", ", supported));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Problem> unexpected(Exception e, HttpServletRequest request) {
        if (e instanceof ErrorResponse framework) {
            int status = framework.getStatusCode().value();
            HttpStatus resolved = HttpStatus.resolve(status);
            return build(status, resolved != null ? resolved.getReasonPhrase() : "Error", null, request, null);
        }
        LOG.error("Unexpected error", e);
        return build(500, "Internal Server Error", "An unexpected error occurred", request, null);
    }

    /** 405 response with an {@code Allow} header. */
    public ResponseEntity<Problem> methodNotAllowed(HttpServletRequest request, String allow) {
        ResponseEntity.BodyBuilder builder = problem(405, request);
        if (allow != null) {
            builder.header(HttpHeaders.ALLOW, allow);
        }
        return builder.body(body(405, "Method Not Allowed", null, request, null));
    }

    private ResponseEntity<Problem> build(int status, String title, String detail, HttpServletRequest request,
                                          List<Problem.FieldError> errors) {
        return problem(status, request).body(body(status, title, detail, request, errors));
    }

    private static ResponseEntity.BodyBuilder problem(int status, HttpServletRequest request) {
        return ResponseEntity.status(status).contentType(PROBLEM_JSON);
    }

    private static Problem body(int status, String title, String detail, HttpServletRequest request,
                                List<Problem.FieldError> errors) {
        TraceContext trace = TraceContext.of(request);
        return new Problem("about:blank", title, status, detail, path(request),
                trace == null ? null : trace.traceId(), errors);
    }

    private static String path(HttpServletRequest request) {
        return "/" + request.getRequestURI().substring(request.getContextPath().length()).replaceFirst("^/", "");
    }

    private static List<Problem.FieldError> toFieldErrors(ConstraintViolationException e) {
        return e.getConstraintViolations().stream()
                .map(v -> new Problem.FieldError(leafPath(v), v.getMessage()))
                .sorted(Comparator.comparing(Problem.FieldError::field))
                .toList();
    }

    /** Keeps only bean property nodes, e.g. "create.request.amount" -> "amount". */
    private static String leafPath(ConstraintViolation<?> v) {
        List<String> names = new ArrayList<>();
        String last = "";
        for (Path.Node node : v.getPropertyPath()) {
            last = node.getName();
            if (node.getKind() == ElementKind.PROPERTY) {
                names.add(node.getName());
            }
        }
        return names.isEmpty() ? last : String.join(".", names);
    }

    private static String fieldPath(MismatchedInputException e) {
        return e.getPath().stream()
                .map(ref -> ref.getFieldName() != null ? ref.getFieldName() : "[" + ref.getIndex() + "]")
                .collect(Collectors.joining("."));
    }
}
