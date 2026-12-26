package com.culitage.guest;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import java.util.UUID;

/**
 * ゲスト（FR-AUTH-04、05）。登録しないでアプリを試すための、みんなで使うアカウント。
 *
 * <p>ユーザー ID とパスワードは、ログイン画面と README に載せる公開の値で、秘密ではない。
 */
public final class Guest {

    /** ゲストを見分ける、決まった ID（ユーザー ID の文字列では見分けない。先に他の人が登録しているかもしれないため） */
    public static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    public static final String LOGIN_ID = "culitage_guest";
    static final String PASSWORD = "sekai-gohan";

    private Guest() {
    }

    /** みんなで使うアカウントにさせてはいけない操作なら、403。 */
    public static void forbid(UUID userId) {
        if (ID.equals(userId)) {
            throw new ApiException(ErrorCode.GUEST_FORBIDDEN, null);
        }
    }

    /** ゲストのログインは、失敗の回数を数えない（わざと間違えて、ほかの人のゲストログインを止められないように）。 */
    public static boolean isLoginId(String loginId) {
        return LOGIN_ID.equalsIgnoreCase(loginId);
    }
}
