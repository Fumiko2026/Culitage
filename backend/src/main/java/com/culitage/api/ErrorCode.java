package com.culitage.api;

import org.springframework.http.HttpStatus;

/**
 * API のエラーコード。フロントが分岐に使う決まった文字列で、docs/api-design.md の 1.4 節と、
 * docs/api/openapi.yaml の {@code Problem.code} の enum と同じ（契約テストが一致を確かめる）。
 */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "入力が正しくありません"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "ログインしていません"),
    BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED, "ユーザー ID またはパスワードが違います"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "この操作をする権限がありません"),
    GUEST_FORBIDDEN(HttpStatus.FORBIDDEN, "ゲストではできません。新規登録すると使えます"),
    CSRF_INVALID(HttpStatus.FORBIDDEN, "CSRF トークンが正しくありません"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "見つかりません"),
    LOGIN_ID_TAKEN(HttpStatus.CONFLICT, "このユーザー ID はすでに使われています"),
    ALREADY_MEMBER(HttpStatus.CONFLICT, "すでにこの旅団の団員です"),
    CONFLICT(HttpStatus.CONFLICT, "いまの状態ではできません"),
    INVITE_EXPIRED(HttpStatus.GONE, "招待リンクの期限が切れています"),
    INVITE_REVOKED(HttpStatus.GONE, "招待リンクは無効にされています"),
    TOO_MANY_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS, "ログインの失敗が続いたため、15 分ほど受け付けません。時間をおいてお試しください"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "サーバーでエラーが起きました");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    /** Problem Details の {@code type}。実在する URL でなくてよい（識別子）。 */
    public String type() {
        return "https://culitage.example/problems/" + name().toLowerCase().replace('_', '-');
    }
}
