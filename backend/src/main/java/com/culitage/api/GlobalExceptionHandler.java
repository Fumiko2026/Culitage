package com.culitage.api;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * すべてのエラーを、{@code application/problem+json}（{@code code} つき）にする。
 * スタックトレースや SQL は返さない（想定外の例外は {@code INTERNAL_ERROR} にして、ログにだけ残す）。
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> handleApi(ApiException e) {
        return respond(Problems.of(e.code(), e.getMessage(), e.errors()));
    }

    // Spring Security の例外。コントローラーから投げられても、ここで 401 / 403 にする（500 にしない）
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException e) {
        return respond(Problems.of(ErrorCode.UNAUTHENTICATED, null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException e) {
        return respond(Problems.of(ErrorCode.FORBIDDEN, null));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception e) {
        log.error("想定外の例外", e);
        return respond(Problems.of(ErrorCode.INTERNAL_ERROR, null));
    }

    /** 入力検証（{@code @Valid}）の失敗。項目ごとのエラーを {@code errors} に入れる。 */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ApiException.FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> new ApiException.FieldError(f.getField(), f.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON)
                .body(Problems.of(ErrorCode.VALIDATION_FAILED, null, errors));
    }

    /**
     * Spring MVC の標準の例外（本文が読めない、メソッド違い、パスが無い、など）。
     * 標準のステータスを保ったまま、{@code code} を付ける。404 は NOT_FOUND、それ以外の 4xx は VALIDATION_FAILED とする
     * （405 や 415 は、フロントのコードからは起きない想定。専用のコードは作らない）。
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ErrorCode code = statusCode.value() == HttpStatus.NOT_FOUND.value() ? ErrorCode.NOT_FOUND
                : statusCode.is4xxClientError() ? ErrorCode.VALIDATION_FAILED : ErrorCode.INTERNAL_ERROR;
        ProblemDetail problem = Problems.of(code, null);
        problem.setStatus(statusCode.value());
        return ResponseEntity.status(statusCode).headers(headers)
                .contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus())
                .contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }
}
