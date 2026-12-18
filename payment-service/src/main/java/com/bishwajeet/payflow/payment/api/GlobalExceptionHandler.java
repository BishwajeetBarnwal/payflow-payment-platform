package com.bishwajeet.payflow.payment.api;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.bishwajeet.payflow.payment.service.IdempotencyConflictException;
import com.bishwajeet.payflow.payment.service.InvalidPaymentException;
import com.bishwajeet.payflow.payment.service.PaymentNotFoundException;

/**
 * Maps domain exceptions to RFC 9457 problem details. Validation errors and missing headers
 * are handled by the Spring base class and also come back as problem details.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(PaymentNotFoundException.class)
    ProblemDetail notFound(PaymentNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Payment not found", ex.getMessage());
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    ProblemDetail idempotencyConflict(IdempotencyConflictException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency key reused", ex.getMessage());
    }

    @ExceptionHandler(InvalidPaymentException.class)
    ProblemDetail invalid(InvalidPaymentException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid payment", ex.getMessage());
    }

    /** Two concurrent requests with the same key: the unique constraint lets only one win. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail concurrentRequest(DataIntegrityViolationException ex) {
        return problem(HttpStatus.CONFLICT, "Concurrent request",
                "A request with this Idempotency-Key is already being processed. Retry shortly.");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
