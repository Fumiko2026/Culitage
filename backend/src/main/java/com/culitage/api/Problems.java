package com.culitage.api;

import java.util.List;
import org.springframework.http.ProblemDetail;

/** エラーのレスポンス本文（RFC 9457 Problem Details）を作る。形は docs/api-design.md の 1.4 節。 */
public final class Problems {

    private Problems() {
    }

    public static ProblemDetail of(ErrorCode code, String detail) {
        return of(code, detail, List.of());
    }

    public static ProblemDetail of(ErrorCode code, String detail, List<ApiException.FieldError> errors) {
        ProblemDetail problem = ProblemDetail.forStatus(code.status());
        problem.setType(java.net.URI.create(code.type()));
        problem.setTitle(code.title());
        if (detail != null) {
            problem.setDetail(detail);
        }
        problem.setProperty("code", code.name());
        if (!errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return problem;
    }
}
