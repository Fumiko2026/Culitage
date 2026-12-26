package com.culitage.auth;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.api.Validation;
import com.culitage.guest.Guest;
import com.culitage.photo.PhotoService;
import com.culitage.user.Me;
import com.culitage.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** 新規登録、ログイン、プロフィール（FR-AUTH-01〜03）。入力の制約は docs/api-design.md の 1.5 節。 */
@Service
class AuthService {

    static final String LOGIN_ID_MESSAGE = "半角の英数字と _ で、3〜20 文字にしてください";
    static final String PASSWORD_MESSAGE = "8 文字以上にしてください（長すぎるものは使えません）";
    static final String DISPLAY_NAME_MESSAGE = "1〜20 文字にしてください";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final LoginAttempts attempts;
    private final PhotoService photos;
    /** ユーザーがいないときも、同じ時間をかけてハッシュを照合する（ユーザーがいるかを、応答の時間で推測されないように） */
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder encoder, LoginAttempts attempts, PhotoService photos) {
        this.users = users;
        this.photos = photos;
        this.encoder = encoder;
        this.attempts = attempts;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    Me signup(String loginId, String password, String displayName) {
        new Validation()
                .require(loginId != null && Validation.LOGIN_ID.matcher(loginId).matches(), "loginId", LOGIN_ID_MESSAGE)
                // BCrypt が扱えるのは 72 バイトまで
                .require(password != null && password.length() >= 8
                        && password.getBytes(StandardCharsets.UTF_8).length <= 72, "password", PASSWORD_MESSAGE)
                .require(Validation.lengthBetween(displayName, 1, 20), "displayName", DISPLAY_NAME_MESSAGE)
                .throwIfInvalid();
        if (users.existsByLoginId(loginId)) {
            throw new ApiException(ErrorCode.LOGIN_ID_TAKEN, null);
        }
        try {
            return users.insert(loginId, encoder.encode(password), displayName.strip());
        } catch (DuplicateKeyException e) {
            // 同時に同じユーザー ID で登録された場合（上の確認をすり抜けたとき）
            throw new ApiException(ErrorCode.LOGIN_ID_TAKEN, null);
        }
    }

    /** ユーザー ID とパスワードを確かめる。ユーザーがいない場合も、パスワードが違う場合も、同じエラーにする。 */
    Me authenticate(String loginId, String password) {
        new Validation()
                .require(loginId != null && !loginId.isEmpty(), "loginId", "入力してください")
                .require(password != null && !password.isEmpty(), "password", "入力してください")
                .throwIfInvalid();
        // 失敗が続いたユーザー ID は、しばらく受け付けない（総当たり対策。正しいパスワードでも）
        boolean guest = Guest.isLoginId(loginId);
        if (!guest && attempts.isBlocked(loginId)) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS, null);
        }
        var credentials = users.findCredentials(loginId);
        boolean matches = encoder.matches(password, credentials.map(c -> c.passwordHash()).orElse(dummyHash));
        if (credentials.isEmpty() || !matches) {
            if (!guest) {
                attempts.recordFailure(loginId);
            }
            throw new ApiException(ErrorCode.BAD_CREDENTIALS, null);
        }
        attempts.recordSuccess(loginId);
        return users.findById(credentials.get().id()).orElseThrow();
    }

    /** ログイン中のユーザー。アカウントがなくなっていたら、セッションを破棄して 401 にする。 */
    Me currentUser(UUID id, Runnable invalidateSession) {
        return users.findById(id).orElseGet(() -> {
            invalidateSession.run();
            throw new ApiException(ErrorCode.UNAUTHENTICATED, null);
        });
    }

    /**
     * 送られた項目だけを変える。{@code avatarPhotoId} は、アバター用にアップロードして検証済みの画像（null で外す）。
     * 差し替えた・外した古い画像は消す（docs/api-design.md の 4.3 節）。
     */
    @org.springframework.transaction.annotation.Transactional
    Me updateProfile(UUID id, JsonNode body) {
        Guest.forbid(id);
        Me current = currentUser(id, () -> { });
        Validation v = new Validation();
        String displayName = current.displayName();
        if (body.has("displayName")) {
            displayName = body.get("displayName").isString() ? body.get("displayName").asString() : null;
            v.require(Validation.lengthBetween(displayName, 1, 20), "displayName", DISPLAY_NAME_MESSAGE);
        }
        boolean changeAvatar = body.has("avatarPhotoId");
        UUID avatar = null;
        if (changeAvatar && !body.get("avatarPhotoId").isNull()) {
            try {
                avatar = UUID.fromString(body.get("avatarPhotoId").asString());
            } catch (RuntimeException e) {
                v.require(false, "avatarPhotoId", "写真の ID の形が正しくありません");
            }
        }
        v.throwIfInvalid();

        users.updateDisplayName(id, displayName.strip());
        if (changeAvatar) {
            UUID old = users.avatarPhotoId(id).orElse(null);
            if (avatar != null && !avatar.equals(old)) {
                photos.requireUsable(id, avatar, PhotoService.Purpose.AVATAR, "avatarPhotoId");
            }
            if (!java.util.Objects.equals(old, avatar)) {
                users.updateAvatar(id, avatar);
                if (old != null) {
                    photos.discard(java.util.List.of(old));
                }
            }
        }
        return users.findById(id).orElseThrow();
    }
}
