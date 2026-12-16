package com.culitage.photo;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.api.Validation;
import com.culitage.storage.ObjectStorage;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 写真のアップロード（料理の写真とアバター）と、S3 のファイルの片付け（docs/api-design.md の 4 章）。
 * ファイル本体はブラウザと S3 の間を直接流れ、サーバーは通さない。
 */
@Service
public class PhotoService {

    static final Duration UPLOAD_TTL = Duration.ofMinutes(5);
    /** 使われないままの写真を消すまでの時間 */
    static final Duration ORPHAN_AGE = Duration.ofHours(24);

    public enum Purpose {
        POST, AVATAR;

        String db() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public record UploadTicket(UUID photoId, String url, Map<String, String> fields, Instant expiresAt) {
    }

    public record Photo(UUID id, String url) {
    }

    /** コミットの後に消す S3 のファイル */
    record DeleteFiles(List<String> keys) {
    }

    private record Row(UUID id, UUID ownerId, String purpose, UUID postId, String contentType, long sizeBytes,
            String storageKey, Instant verifiedAt) {
    }

    private static final Logger log = LoggerFactory.getLogger(PhotoService.class);

    private final JdbcClient jdbc;
    private final ObjectStorage storage;
    private final PhotoUrls urls;
    private final ApplicationEventPublisher events;

    PhotoService(JdbcClient jdbc, ObjectStorage storage, PhotoUrls urls, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.urls = urls;
        this.events = events;
    }

    /** アップロードを始める。種類とサイズをここで確かめ、署名付き POST の条件にも入れる（S3 も確かめる） */
    @Transactional
    public UploadTicket start(UUID userId, String purpose, String contentType, Long sizeBytes) {
        new Validation()
                .require("post".equals(purpose) || "avatar".equals(purpose), "purpose", "post か avatar にしてください")
                .require(contentType != null && PhotoTypes.CONTENT_TYPES.contains(contentType), "contentType",
                        "JPEG、PNG、WebP の写真にしてください")
                .require(sizeBytes != null && sizeBytes >= 1 && sizeBytes <= PhotoTypes.MAX_BYTES, "sizeBytes",
                        "写真は 1 枚 10MB までにしてください")
                .throwIfInvalid();
        UUID id = UUID.randomUUID();
        // キーにファイル名は入れない（ファイル名から、だれの何の写真かを推測されないように）
        String key = purpose + "/" + userId + "/" + id;
        jdbc.sql("INSERT INTO photos (id, owner_id, purpose, content_type, size_bytes, storage_key) VALUES (?, ?, ?, ?, ?, ?)")
                .params(id, userId, purpose, contentType, sizeBytes, key).update();
        ObjectStorage.PostForm form = storage.presignPost(key, contentType, sizeBytes, UPLOAD_TTL);
        return new UploadTicket(id, form.url(), form.fields(), form.expiresAt());
    }

    /**
     * アップロードの完了。S3 のファイルのサイズと先頭バイトを確かめ、合えば検証済みにする。合わなければ消して 400。
     * 400 を返すときも、消したことは取り消さない（noRollbackFor）
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Photo complete(UUID userId, UUID photoId) {
        Row r = find(photoId).filter(x -> x.ownerId().equals(userId))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
        if (r.verifiedAt() == null) {
            boolean ok = storage.size(r.storageKey()).filter(size -> size == r.sizeBytes()).isPresent()
                    && PhotoTypes.matches(r.contentType(), storage.head(r.storageKey(), PhotoTypes.HEAD_BYTES));
            if (!ok) {
                jdbc.sql("DELETE FROM photos WHERE id = ?").param(photoId).update();
                events.publishEvent(new DeleteFiles(List.of(r.storageKey())));
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "写真が届いていないか、形式が申告と違います");
            }
            jdbc.sql("UPDATE photos SET verified_at = now() WHERE id = ?").param(photoId).update();
        }
        return new Photo(photoId, urls.url(r.storageKey(), r.contentType()));
    }

    private java.util.Optional<Row> find(UUID photoId) {
        return jdbc.sql("SELECT id, owner_id, purpose, post_id, content_type, size_bytes, storage_key, verified_at "
                        + "FROM photos WHERE id = ?")
                .param(photoId)
                .query((rs, n) -> new Row(rs.getObject("id", UUID.class), rs.getObject("owner_id", UUID.class),
                        rs.getString("purpose"), rs.getObject("post_id", UUID.class), rs.getString("content_type"),
                        rs.getLong("size_bytes"), rs.getString("storage_key"),
                        rs.getObject("verified_at", java.time.OffsetDateTime.class) == null ? null
                                : rs.getObject("verified_at", java.time.OffsetDateTime.class).toInstant()))
                .optional();
    }

    /**
     * 自分がアップロードした、検証済みで、まだどこにも使っていない、用途の合う写真か。違えば 400。
     * アバターは、いまのアバターでもよい（同じものを指定し直したとき）。
     */
    public void requireUsable(UUID userId, UUID photoId, Purpose purpose, String field) {
        boolean ok = find(photoId).filter(r -> r.ownerId().equals(userId) && r.verifiedAt() != null
                        && r.purpose().equals(purpose.db()) && r.postId() == null)
                .isPresent();
        if (!ok) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "使えない写真です",
                    List.of(new com.culitage.api.ApiException.FieldError(field,
                            "アップロードした写真を指定してください")));
        }
    }

    /** 写真の行を消し、S3 のファイルをコミットの後に消す */
    public void discard(Collection<UUID> photoIds) {
        if (photoIds.isEmpty()) {
            return;
        }
        List<String> keys = jdbc.sql("DELETE FROM photos WHERE id IN (:ids) RETURNING storage_key")
                .param("ids", photoIds).query(String.class).list();
        deleteFilesAfterCommit(keys);
    }

    /** S3 のファイルを、コミットの後に消す（DB が失敗したら消さない）。行が連鎖で消える前に、キーを集めて呼ぶ */
    public void deleteFilesAfterCommit(List<String> keys) {
        if (!keys.isEmpty()) {
            events.publishEvent(new DeleteFiles(keys));
        }
    }

    /** 旅団の中の、ある人（null なら全員）の投稿の写真のキー。キック・抜ける・旅団の削除の前に集める */
    public List<String> postPhotoKeys(UUID brigadeId, UUID authorId) {
        return jdbc.sql("""
                SELECT ph.storage_key FROM photos ph JOIN posts p ON p.id = ph.post_id
                 WHERE p.brigade_id = :brigade AND (CAST(:author AS uuid) IS NULL OR p.author_id = :author)""")
                .param("brigade", brigadeId).param("author", authorId).query(String.class).list();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onDeleteFiles(DeleteFiles e) {
        storage.deleteAll(e.keys());
    }

    /** 使われないまま 24 時間たった写真（投稿に付いていない料理の写真、だれのアバターでもない画像）を消す（1 時間ごと） */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public void cleanOrphans() {
        List<String> keys = jdbc.sql("""
                DELETE FROM photos ph
                 WHERE ph.post_id IS NULL AND ph.created_at < ?
                   AND NOT EXISTS (SELECT 1 FROM users u WHERE u.avatar_photo_id = ph.id)
                RETURNING ph.storage_key""")
                .param(java.time.OffsetDateTime.now().minus(ORPHAN_AGE)).query(String.class).list();
        storage.deleteAll(keys);
        if (!keys.isEmpty()) {
            log.info("使われていない写真を {} 件消しました", keys.size());
        }
    }
}
