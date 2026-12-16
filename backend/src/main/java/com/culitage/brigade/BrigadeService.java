package com.culitage.brigade;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.api.Validation;
import com.culitage.brigade.BrigadeViews.Brigade;
import com.culitage.brigade.BrigadeViews.BrigadeSummary;
import com.culitage.brigade.BrigadeViews.Member;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 旅団と団員（FR-TEAM-01、04、05、要件定義書 3 章の権限表）。権限の表は docs/api-design.md の 3 章。
 *
 * <p>写真のファイル（S3）を消すのは、写真のアップロード（Phase 7 の手順 4）で足す。いまは写真を作れないので、消すものはない。
 */
@Service
class BrigadeService {

    static final String NAME_MESSAGE = "1〜30 文字にしてください";

    private final BrigadeRepository brigades;
    private final BrigadeAccess access;

    BrigadeService(BrigadeRepository brigades, BrigadeAccess access) {
        this.brigades = brigades;
        this.access = access;
    }

    List<BrigadeSummary> listFor(UUID userId) {
        return brigades.listFor(userId);
    }

    private static String validName(String name) {
        new Validation().require(Validation.lengthBetween(name, 1, 30), "name", NAME_MESSAGE).throwIfInvalid();
        return name.strip();
    }

    @Transactional
    Brigade create(UUID userId, String name) {
        UUID id = brigades.create(validName(name), userId);
        return brigades.find(id, Role.LEADER).orElseThrow();
    }

    Brigade get(UUID brigadeId, UUID userId) {
        Role role = access.requireMember(brigadeId, userId);
        return brigades.find(brigadeId, role).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
    }

    @Transactional
    Brigade rename(UUID brigadeId, UUID userId, String name) {
        access.requireLeader(brigadeId, userId);
        brigades.rename(brigadeId, validName(name));
        return brigades.find(brigadeId, Role.LEADER).orElseThrow();
    }

    @Transactional
    void delete(UUID brigadeId, UUID userId) {
        access.requireLeader(brigadeId, userId);
        brigades.delete(brigadeId);
    }

    List<Member> members(UUID brigadeId, UUID userId) {
        access.requireMember(brigadeId, userId);
        return brigades.members(brigadeId);
    }

    /** キック。団長だけ。団長が自分を指定したら 409、団員でない人を指定したら 404 */
    @Transactional
    void kick(UUID brigadeId, UUID userId, UUID targetId) {
        access.requireLeader(brigadeId, userId);
        if (userId.equals(targetId)) {
            throw new ApiException(ErrorCode.CONFLICT, "団長は自分をキックできません。旅団を削除してください");
        }
        brigades.roleOf(brigadeId, targetId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
        brigades.removeMember(brigadeId, targetId);
    }

    /** 旅団から抜ける。団長は抜けられない（409。旅団を削除する） */
    @Transactional
    void leave(UUID brigadeId, UUID userId) {
        if (access.requireMember(brigadeId, userId) == Role.LEADER) {
            throw new ApiException(ErrorCode.CONFLICT, "団長は旅団から抜けられません。旅団を削除してください");
        }
        brigades.removeMember(brigadeId, userId);
    }
}
