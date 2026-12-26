package com.culitage.guest;

import com.culitage.photo.PhotoService;
import com.culitage.storage.ObjectStorage;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ゲストと見本の旅団を、最初の状態に戻す（FR-AUTH-05）。起動のときと、毎日 4:30（日本時間）。
 *
 * <p>消すのは、決まった ID のユーザー 2 人（ゲストと、見本の団長）と、その 2 人が団長の旅団だけ。
 */
@Component
public class GuestDemo {

    /** 見本の旅団の団長。ログインには使わない */
    static final UUID GUIDE_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    static final String GUIDE_LOGIN_ID = "culitage_guide";
    /** タージ・マハル（インド）。見本の投稿がない遺産にして、お題クリアを試せるようにする */
    static final int TOPIC_SITE = 252;
    /** 見本の絵の置き場所（S3）。絵は毎回同じなので、消さずに上書きする */
    private static final String IMAGE_PREFIX = "guest-demo/";

    private record Sample(int siteId, String dish, String memo, String image, int daysAgo) {
    }

    /** 古い順。遺産は、ローマ歴史地区、マチュ・ピチュ、アンコール、古都京都 */
    private static final List<Sample> SAMPLES = List.of(
            new Sample(91, "トマトとバジルのパスタ", "ローマの街を思いながら。バジルは最後にのせるのがコツ！", "pasta.jpg", 12),
            new Sample(274, "セビーチェ", "ペルーの魚のマリネ。レモンをたっぷりしぼりました。", "ceviche.jpg", 8),
            new Sample(668, "アモック", "カンボジアの、魚のココナッツカレー蒸し。やさしい味です。", "amok.jpg", 4),
            new Sample(688, "だし巻き卵", "京都といえば、おだし。巻くのに 3 回失敗しました。", "dashimaki.jpg", 1));

    private static final Logger log = LoggerFactory.getLogger(GuestDemo.class);

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final PhotoService photos;
    private final ObjectStorage storage;
    private final TransactionTemplate tx;

    GuestDemo(JdbcClient jdbc, PasswordEncoder encoder, PhotoService photos, ObjectStorage storage,
            TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.photos = photos;
        this.storage = storage;
        this.tx = tx;
    }

    /** 失敗しても、アプリの起動は止めない（ゲストが使えないだけにする） */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Tokyo")
    void resetSafely() {
        try {
            reset();
        } catch (IOException | RuntimeException e) {
            log.error("ゲストと見本の旅団を作り直せませんでした", e);
        }
    }

    public void reset() throws IOException {
        Map<String, Integer> sizes = new LinkedHashMap<>();
        for (Sample s : SAMPLES) {
            byte[] image = new ClassPathResource("guest/" + s.image()).getContentAsByteArray();
            storage.put(IMAGE_PREFIX + s.image(), "image/jpeg", image);
            sizes.put(s.image(), image.length);
        }
        String guestHash = encoder.encode(Guest.PASSWORD);
        // 見本の団長は、だれも知らないパスワードにする
        String guideHash = encoder.encode(UUID.randomUUID().toString());
        tx.executeWithoutResult(status -> {
            clear();
            boolean taken = jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE lower(login_id) IN (?, ?))")
                    .params(Guest.LOGIN_ID, GUIDE_LOGIN_ID).query(Boolean.class).single();
            if (taken) {
                log.warn("ゲスト用のユーザー ID をほかの人が使っているので、ゲストを作りません");
                return;
            }
            insertUser(Guest.ID, Guest.LOGIN_ID, guestHash, "ゲスト");
            insertUser(GUIDE_ID, GUIDE_LOGIN_ID, guideHash, "見本の団長");
            insertBrigade(sizes);
        });
    }

    private void clear() {
        List<UUID> ids = List.of(Guest.ID, GUIDE_ID);
        // 行が連鎖で消える前に、2 人の写真と、2 人の旅団に付いた写真のファイルを集める
        List<String> keys = jdbc.sql("""
                SELECT ph.storage_key FROM photos ph LEFT JOIN posts p ON p.id = ph.post_id
                 WHERE ph.owner_id IN (:ids)
                    OR p.brigade_id IN (SELECT brigade_id FROM brigade_members WHERE user_id IN (:ids) AND role = 'leader')""")
                .param("ids", ids).query(String.class).list();
        photos.deleteFilesAfterCommit(keys.stream().filter(k -> !k.startsWith(IMAGE_PREFIX)).toList());
        jdbc.sql("DELETE FROM brigades WHERE id IN "
                        + "(SELECT brigade_id FROM brigade_members WHERE user_id IN (:ids) AND role = 'leader')")
                .param("ids", ids).update();
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", ids).update();
    }

    private void insertUser(UUID id, String loginId, String hash, String displayName) {
        jdbc.sql("INSERT INTO users (id, login_id, password_hash, display_name) VALUES (?, ?, ?, ?)")
                .params(id, loginId, hash, displayName).update();
    }

    private void insertBrigade(Map<String, Integer> sizes) {
        UUID brigade = jdbc.sql("INSERT INTO brigades (name) VALUES ('見本のごはん旅団') RETURNING id")
                .query(UUID.class).single();
        jdbc.sql("INSERT INTO brigade_members (brigade_id, user_id, role) VALUES (?, ?, 'leader'), (?, ?, 'member')")
                .params(brigade, GUIDE_ID, brigade, Guest.ID).update();
        jdbc.sql("UPDATE brigades SET topic_site_id = ?, topic_set_by = ?, topic_set_at = now() WHERE id = ?")
                .params(TOPIC_SITE, GUIDE_ID, brigade).update();
        for (Sample s : SAMPLES) {
            UUID post = jdbc.sql("""
                    INSERT INTO posts (brigade_id, author_id, site_id, dish_name, memo, created_at, updated_at)
                    VALUES (:brigade, :author, :site, :dish, :memo,
                            now() - make_interval(days => :days), now() - make_interval(days => :days))
                    RETURNING id""")
                    .param("brigade", brigade).param("author", GUIDE_ID).param("site", s.siteId())
                    .param("dish", s.dish()).param("memo", s.memo()).param("days", s.daysAgo())
                    .query(UUID.class).single();
            jdbc.sql("""
                    INSERT INTO photos (owner_id, purpose, post_id, position, content_type, size_bytes, storage_key, verified_at)
                    VALUES (?, 'post', ?, 1, 'image/jpeg', ?, ?, now())""")
                    .params(GUIDE_ID, post, sizes.get(s.image()), IMAGE_PREFIX + s.image()).update();
        }
    }
}
