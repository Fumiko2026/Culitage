package com.culitage.post;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.api.Validation;
import com.culitage.brigade.BrigadeAccess;
import com.culitage.brigade.BrigadeViews.SiteRef;
import com.culitage.brigade.Role;
import com.culitage.photo.PhotoService;
import com.culitage.photo.PhotoUrls;
import com.culitage.site.SiteService;
import com.culitage.user.UserSummary;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/**
 * ごはん投稿（FR-POST-01〜05、FR-TEAM-07）。投稿を見られるのは、その旅団の団員だけ（ほかは 404）。
 * 編集は投稿した本人だけ、削除は本人と団長（要件定義書 3 章の権限表）。
 */
@Service
class PostService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;
    static final Pattern URL = Pattern.compile("^https?://\\S+$");

    record Post(UUID id, UUID brigadeId, SiteRef site, UserSummary author, String dishName, String memo, String recipe,
            String referenceUrl, List<PhotoService.Photo> photos, OffsetDateTime createdAt, OffsetDateTime updatedAt,
            boolean canEdit, boolean canDelete) {
    }

    record CreatedPost(UUID id, UUID brigadeId, SiteRef site, UserSummary author, String dishName, String memo,
            String recipe, String referenceUrl, List<PhotoService.Photo> photos, OffsetDateTime createdAt,
            OffsetDateTime updatedAt, boolean canEdit, boolean canDelete, boolean topicCleared) {

        static CreatedPost of(Post p, boolean topicCleared) {
            return new CreatedPost(p.id(), p.brigadeId(), p.site(), p.author(), p.dishName(), p.memo(), p.recipe(),
                    p.referenceUrl(), p.photos(), p.createdAt(), p.updatedAt(), p.canEdit(), p.canDelete(), topicCleared);
        }
    }

    record PostPage(List<Post> items, UUID nextBefore) {
    }

    private final JdbcClient jdbc;
    private final BrigadeAccess access;
    private final SiteService sites;
    private final PhotoService photos;
    private final PhotoUrls urls;

    PostService(JdbcClient jdbc, BrigadeAccess access, SiteService sites, PhotoService photos, PhotoUrls urls) {
        this.jdbc = jdbc;
        this.access = access;
        this.sites = sites;
        this.photos = photos;
        this.urls = urls;
    }

    // ---- 読む

    private static final String SELECT = """
            SELECT p.id, p.brigade_id, p.dish_name, p.memo, p.recipe, p.reference_url, p.created_at, p.updated_at,
                   s.id AS site_id, s.name_ja AS site_name_ja, s.name_en AS site_name_en,
                   %s
              FROM posts p
              JOIN sites s ON s.id = p.site_id
              JOIN users u ON u.id = p.author_id
              %s
            """.formatted(PhotoUrls.userColumns("u", "ap", "author"), PhotoUrls.avatarJoin("u", "ap"));

    /** 行から投稿を作る（写真は後で入れる） */
    private Post row(java.sql.ResultSet rs, UUID me, Role myRole) throws java.sql.SQLException {
        UserSummary author = urls.user(rs, "author");
        return new Post(rs.getObject("id", UUID.class), rs.getObject("brigade_id", UUID.class),
                new SiteRef(rs.getInt("site_id"), rs.getString("site_name_ja"), rs.getString("site_name_en")), author,
                rs.getString("dish_name"), rs.getString("memo"), rs.getString("recipe"), rs.getString("reference_url"),
                new ArrayList<>(), rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class), author.id().equals(me),
                author.id().equals(me) || myRole == Role.LEADER);
    }

    /** 投稿の写真を、並べた順で入れる */
    private List<Post> withPhotos(List<Post> posts) {
        if (posts.isEmpty()) {
            return posts;
        }
        Map<UUID, Post> byId = new LinkedHashMap<>();
        posts.forEach(p -> byId.put(p.id(), p));
        jdbc.sql("SELECT post_id, id, storage_key, content_type FROM photos WHERE post_id IN (:ids) ORDER BY post_id, position")
                .param("ids", byId.keySet())
                .query(rs -> {
                    byId.get(rs.getObject("post_id", UUID.class)).photos().add(new PhotoService.Photo(
                            rs.getObject("id", UUID.class), urls.url(rs.getString("storage_key"), rs.getString("content_type"))));
                });
        return posts;
    }

    /** 投稿の一覧（新しい順、カーソル方式）。{@code siteId} があれば、その遺産の投稿だけ */
    PostPage list(UUID brigadeId, UUID me, Integer siteId, Integer limit, UUID before) {
        Role role = access.requireMember(brigadeId, me);
        int n = limit == null ? DEFAULT_LIMIT : limit;
        new Validation().require(n >= 1 && n <= MAX_LIMIT, "limit", "1〜50 にしてください").throwIfInvalid();
        List<Post> rows = jdbc.sql(SELECT + """
                 WHERE p.brigade_id = :brigade
                   AND (CAST(:site AS integer) IS NULL OR p.site_id = :site)
                   AND (CAST(:before AS uuid) IS NULL OR p.id < :before)
                 ORDER BY p.id DESC
                 LIMIT :limit""")
                .param("brigade", brigadeId).param("site", siteId).param("before", before).param("limit", n + 1)
                .query((rs, i) -> row(rs, me, role)).list();
        UUID next = rows.size() > n ? rows.get(n - 1).id() : null;
        return new PostPage(withPhotos(new ArrayList<>(rows.subList(0, Math.min(n, rows.size())))), next);
    }

    /** 投稿の旅団と投稿した人。なければ 404 */
    private record Owner(UUID brigadeId, UUID authorId) {
    }

    private Owner owner(UUID postId) {
        return jdbc.sql("SELECT brigade_id, author_id FROM posts WHERE id = ?").param(postId)
                .query((rs, n) -> new Owner(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class))).optional()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
    }

    Post get(UUID postId, UUID me) {
        Owner o = owner(postId);
        Role role = access.requireMember(o.brigadeId(), me); // 団員でなければ、投稿があることも教えない
        return load(postId, me, role);
    }

    private Post load(UUID postId, UUID me, Role role) {
        return withPhotos(List.of(jdbc.sql(SELECT + " WHERE p.id = ?").param(postId)
                .query((rs, i) -> row(rs, me, role)).single())).get(0);
    }

    // ---- 書く

    private record Fields(String dishName, String memo, String recipe, String referenceUrl) {
    }

    private static String text(JsonNode body, String field) {
        JsonNode n = body.get(field);
        return n == null || n.isNull() ? null : n.isString() ? n.asString() : "\u0000"; // 文字列でなければ、検証で落とす
    }

    /** 送られた項目を検証する。{@code current} が null なら作成（料理名は必須） */
    private Fields fields(JsonNode body, Fields current, Validation v) {
        String dishName = body.has("dishName") ? text(body, "dishName") : current == null ? null : current.dishName();
        String memo = body.has("memo") ? text(body, "memo") : current == null ? "" : current.memo();
        String recipe = body.has("recipe") ? text(body, "recipe") : current == null ? "" : current.recipe();
        String url = body.has("referenceUrl") ? text(body, "referenceUrl") : current == null ? null : current.referenceUrl();
        memo = memo == null ? "" : memo;
        recipe = recipe == null ? "" : recipe;
        if (url != null && url.isBlank()) {
            url = null;
        }
        v.require(Validation.lengthBetween(dishName, 1, 60) && !dishName.contains("\u0000"), "dishName", "料理名を 1〜60 文字で入れてください")
                .require(Validation.lengthBetween(memo, 0, 300) && !memo.contains("\u0000"), "memo", "300 文字までにしてください")
                .require(recipe.codePointCount(0, recipe.length()) <= 3000 && !recipe.contains("\u0000"), "recipe",
                        "3,000 文字までにしてください")
                .require(url == null || (url.length() <= 2000 && !url.contains("\u0000") && URL.matcher(url.strip()).matches()), "referenceUrl",
                        "http:// か https:// で始まる URL にしてください");
        return new Fields(dishName == null ? null : dishName.strip(), memo.strip(), recipe.strip(),
                url == null ? null : url.strip());
    }

    /** 写真の ID の一覧（1〜4 枚、重なりなし） */
    private static List<UUID> photoIds(JsonNode body, Validation v) {
        List<UUID> ids = new ArrayList<>();
        JsonNode arr = body.get("photoIds");
        boolean ok = arr != null && arr.isArray();
        if (ok) {
            for (JsonNode n : arr) {
                try {
                    ids.add(UUID.fromString(n.asString()));
                } catch (RuntimeException e) {
                    ok = false;
                }
            }
        }
        v.require(ok && ids.size() >= 1 && ids.size() <= 4 && new HashSet<>(ids).size() == ids.size(), "photoIds",
                "写真を 1〜4 枚えらんでください");
        return ids;
    }

    private void placePhotos(UUID postId, List<UUID> ids) {
        for (int i = 0; i < ids.size(); i++) {
            jdbc.sql("UPDATE photos SET post_id = ?, position = ? WHERE id = ?").params(postId, i + 1, ids.get(i)).update();
        }
    }

    @Transactional
    CreatedPost create(UUID brigadeId, UUID me, JsonNode body) {
        Role role = access.requireMember(brigadeId, me);
        Validation v = new Validation();
        JsonNode site = body.get("siteId");
        int siteId = site != null && site.isInt() ? site.asInt() : -1;
        v.require(sites.exists(siteId), "siteId", "世界遺産をえらんでください");
        Fields f = fields(body, null, v);
        List<UUID> ids = photoIds(body, v);
        v.throwIfInvalid();
        ids.forEach(id -> photos.requireUsable(me, id, PhotoService.Purpose.POST, "photoIds"));

        UUID postId = jdbc.sql("""
                INSERT INTO posts (brigade_id, author_id, site_id, dish_name, memo, recipe, reference_url)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(brigadeId, me, siteId, f.dishName(), f.memo(), f.recipe(), f.referenceUrl())
                .query(UUID.class).single();
        placePhotos(postId, ids);
        return CreatedPost.of(load(postId, me, role), isTopicClear(brigadeId, postId));
    }

    /** この投稿が、お題クリアの投稿か（お題を決めた後の、お題の遺産への最初の投稿。docs/db-design.md の 3.3 節） */
    private boolean isTopicClear(UUID brigadeId, UUID postId) {
        return jdbc.sql("""
                SELECT p.id FROM brigades b
                  JOIN posts p ON p.brigade_id = b.id AND p.site_id = b.topic_site_id AND p.created_at >= b.topic_set_at
                 WHERE b.id = ? ORDER BY p.created_at, p.id LIMIT 1""")
                .param(brigadeId).query(UUID.class).optional().map(postId::equals).orElse(false);
    }

    /** 編集。投稿した本人だけ（団長でも、他人の投稿は 403）。遺産は変えられない */
    @Transactional
    Post update(UUID postId, UUID me, JsonNode body) {
        Owner o = owner(postId);
        Role role = access.requireMember(o.brigadeId(), me);
        if (!o.authorId().equals(me)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "ほかの人の投稿は編集できません");
        }
        Post current = load(postId, me, role);
        Validation v = new Validation();
        v.require(!body.has("siteId"), "siteId", "遺産は変えられません。消して投稿し直してください");
        Fields f = fields(body, new Fields(current.dishName(), current.memo(), current.recipe(), current.referenceUrl()), v);
        List<UUID> ids = body.has("photoIds") ? photoIds(body, v) : null;
        v.throwIfInvalid();

        jdbc.sql("UPDATE posts SET dish_name = ?, memo = ?, recipe = ?, reference_url = ?, updated_at = now() WHERE id = ?")
                .params(f.dishName(), f.memo(), f.recipe(), f.referenceUrl(), postId).update();
        if (ids != null) {
            List<UUID> existing = current.photos().stream().map(PhotoService.Photo::id).toList();
            for (UUID id : ids) {
                if (!existing.contains(id)) {
                    photos.requireUsable(me, id, PhotoService.Purpose.POST, "photoIds");
                }
            }
            photos.discard(existing.stream().filter(id -> !ids.contains(id)).toList()); // 外した写真は消す
            placePhotos(postId, ids);
        }
        return load(postId, me, role);
    }

    /** 削除。投稿した本人と団長だけ（ほかの団員は 403）。写真も消える */
    @Transactional
    void delete(UUID postId, UUID me) {
        Owner o = owner(postId);
        Role role = access.requireMember(o.brigadeId(), me);
        if (!o.authorId().equals(me) && role != Role.LEADER) {
            throw new ApiException(ErrorCode.FORBIDDEN, "ほかの人の投稿は、団長だけが消せます");
        }
        photos.deleteFilesAfterCommit(jdbc.sql("SELECT storage_key FROM photos WHERE post_id = ?").param(postId)
                .query(String.class).list());
        jdbc.sql("DELETE FROM posts WHERE id = ?").param(postId).update(); // 写真の行は連鎖で消える
    }
}
