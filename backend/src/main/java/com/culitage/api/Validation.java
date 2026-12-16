package com.culitage.api;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** リクエストの入力検証。項目ごとのエラーを集めて、まとめて {@code VALIDATION_FAILED}（400）にする。値は docs/api-design.md の 1.5 節。 */
public final class Validation {

    private final List<ApiException.FieldError> errors = new ArrayList<>();

    public static final Pattern LOGIN_ID = Pattern.compile("^[A-Za-z0-9_]{3,20}$");

    public Validation require(boolean ok, String field, String message) {
        if (!ok) {
            errors.add(new ApiException.FieldError(field, message));
        }
        return this;
    }

    /** 前後の空白を除いた文字数（コードポイント）が範囲内か。null は範囲外として扱う（DB の CHECK と同じ数え方）。 */
    public static boolean lengthBetween(String value, int min, int max) {
        if (value == null) {
            return false;
        }
        String trimmed = value.strip();
        int n = trimmed.codePointCount(0, trimmed.length());
        return n >= min && n <= max;
    }

    /** エラーがあれば、400 を投げる。 */
    public void throwIfInvalid() {
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "入力が正しくありません", List.copyOf(errors));
        }
    }
}
