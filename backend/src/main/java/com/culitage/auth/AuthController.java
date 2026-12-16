package com.culitage.auth;

import com.culitage.security.AppUser;
import com.culitage.security.SessionLogin;
import com.culitage.user.Me;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 認証とプロフィール（FR-AUTH-01〜03）。仕様は docs/api/openapi.yaml の auth。 */
@RestController
class AuthController {

    private final AuthService auth;
    private final SessionLogin sessionLogin;

    AuthController(AuthService auth, SessionLogin sessionLogin) {
        this.auth = auth;
        this.sessionLogin = sessionLogin;
    }

    record SignupRequest(String loginId, String password, String displayName) {
    }

    record LoginRequest(String loginId, String password) {
    }

    @PostMapping("/api/auth/signup")
    ResponseEntity<Me> signup(@RequestBody SignupRequest body, HttpServletRequest request, HttpServletResponse response) {
        Me me = auth.signup(body.loginId(), body.password(), body.displayName());
        sessionLogin.establish(new AppUser(me.id(), me.loginId()), request, response);
        return ResponseEntity.status(HttpStatus.CREATED).body(me);
    }

    @PostMapping("/api/auth/login")
    Me login(@RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        Me me = auth.authenticate(body.loginId(), body.password());
        sessionLogin.establish(new AppUser(me.id(), me.loginId()), request, response);
        return me;
    }

    @PostMapping("/api/auth/logout")
    ResponseEntity<Void> logout(HttpServletRequest request) {
        sessionLogin.clear(request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/me")
    Me me(@AuthenticationPrincipal AppUser principal, HttpServletRequest request) {
        return auth.currentUser(principal.id(), () -> sessionLogin.clear(request));
    }

    @PatchMapping("/api/me")
    Me updateMe(@AuthenticationPrincipal AppUser principal, @RequestBody JsonNode body) {
        return auth.updateProfile(principal.id(), body);
    }
}
