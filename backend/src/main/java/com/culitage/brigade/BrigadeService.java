package com.culitage.brigade;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.api.Validation;
import com.culitage.brigade.BrigadeViews.Brigade;
import com.culitage.brigade.BrigadeViews.BrigadeSummary;
import com.culitage.brigade.BrigadeViews.Member;
import java.util.List;
import java.util.UUID;
import com.culitage.brigade.BrigadeViews.Topic;
import com.culitage.guest.Guest;
import com.culitage.photo.PhotoService;
import com.culitage.site.SiteService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 旅団と団員（FR-TEAM-01、04、05、要件定義書 3 章の権限表）。権限の表は docs/api-design.md の 3 章。
 *
 * <p>旅団の削除・キック・抜けるで消える投稿の写真は、行が連鎖で消える前に S3 のキーを集め、コミットの後でファイルを消す
 * （docs/api-design.md の 4.3 節）。
 */
@Service
class BrigadeService {

    static final String NAME_MESSAGE = "1〜30 文字にしてください";

    private final BrigadeRepository brigades;
    private final BrigadeAccess access;
    private final PhotoService photos;
    private final SiteService sites;

    BrigadeService(BrigadeRepository brigades, BrigadeAccess access, PhotoService photos, SiteService sites) {
        this.brigades = brigades;
        this.access = access;
        this.photos = photos;
        this.sites = sites;
    }

    /**
     * お題を決める・変える（FR-TEAM-06）。団員ならだれでも。決めた人と日時を記録する。
     * 同じ遺産を選び直しても、決めた日時は新しくなる（そこからの投稿がお題クリアになる。FR-TEAM-07）
     */
    @Transactional
    Topic setTopic(UUID brigadeId, UUID userId, Integer siteId) {
        Role role = access.requireMember(brigadeId, userId);
        new Validation().require(siteId != null && sites.exists(siteId), "siteId", "世界遺産をえらんでください").throwIfInvalid();
        brigades.setTopic(brigadeId, siteId, userId);
        return brigades.find(brigadeId, role).orElseThrow().topic();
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
        photos.deleteFilesAfterCommit(photos.postPhotoKeys(brigadeId, null));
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
        photos.deleteFilesAfterCommit(photos.postPhotoKeys(brigadeId, targetId));
        brigades.removeMember(brigadeId, targetId);
    }

    /** 旅団から抜ける。団長は抜けられない（409。旅団を削除する） */
    @Transactional
    void leave(UUID brigadeId, UUID userId) {
        if (access.requireMember(brigadeId, userId) == Role.LEADER) {
            throw new ApiException(ErrorCode.CONFLICT, "団長は旅団から抜けられません。旅団を削除してください");
        }
        Guest.forbid(userId);
        photos.deleteFilesAfterCommit(photos.postPhotoKeys(brigadeId, userId));
        brigades.removeMember(brigadeId, userId);
    }
}
