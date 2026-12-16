package com.culitage.api;

import java.util.List;

/** API のエラーとして返す例外。{@link GlobalExceptionHandler} が Problem Details にする。 */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final List<FieldError> errors;

    public ApiException(ErrorCode code, String detail) {
        this(code, detail, List.of());
    }

    public ApiException(ErrorCode code, String detail, List<FieldError> errors) {
        super(detail);
        this.code = code;
        this.errors = errors;
    }

    public ErrorCode code() {
        return code;
    }

    public List<FieldError> errors() {
        return errors;
    }

    /** 入力検証のエラーの 1 項目。 */
    public record FieldError(String field, String message) {
    }
}
