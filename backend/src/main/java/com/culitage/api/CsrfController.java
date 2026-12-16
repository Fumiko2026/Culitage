package com.culitage.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CSRF トークンの発行。Cookie（XSRF-TOKEN）への書き込みは {@code CsrfCookieFilter} が行うので、ここは何もしない。
 * フロントは、状態を変える API を呼ぶ前に（最初の 1 回）これを呼ぶ。
 */
@RestController
class CsrfController {

    @GetMapping("/api/csrf")
    ResponseEntity<Void> csrf() {
        return ResponseEntity.noContent().build();
    }
}
