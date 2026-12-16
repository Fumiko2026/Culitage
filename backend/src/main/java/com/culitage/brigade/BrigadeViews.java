package com.culitage.brigade;

import com.culitage.user.UserSummary;
import java.time.OffsetDateTime;
import java.util.UUID;

/** 旅団の API の応答（docs/api/openapi.yaml の schemas）。 */
public final class BrigadeViews {

    private BrigadeViews() {
    }

    /** 遺産の名前だけ（SiteRef） */
    public record SiteRef(int id, String nameJa, String nameEn) {
    }

    /** お題クリアの投稿の要約（PostRef） */
    public record PostRef(UUID id, String dishName, UserSummary author, OffsetDateTime createdAt) {
    }

    /** お題（Topic）。決めた人は、旅団を抜けたら null */
    public record Topic(SiteRef site, UserSummary setBy, OffsetDateTime setAt, PostRef clearedBy) {
    }

    /** 旅団一覧の 1 行（BrigadeSummary） */
    public record BrigadeSummary(UUID id, String name, Role myRole, int memberCount, int stampCount, SiteRef topicSite) {
    }

    /** 旅団（Brigade） */
    public record Brigade(UUID id, String name, Role myRole, int memberCount, OffsetDateTime createdAt, Topic topic) {
    }

    /** 団員（Member） */
    public record Member(UserSummary user, Role role, OffsetDateTime joinedAt) {
    }
}
