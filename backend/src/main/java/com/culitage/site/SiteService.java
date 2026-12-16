package com.culitage.site;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.site.SiteViews.Country;
import com.culitage.site.SiteViews.SiteCatalog;
import com.culitage.site.SiteViews.SiteDetail;
import com.culitage.site.SiteViews.SiteSummary;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * 世界遺産と国（FR-SITE-01〜03）。データはマイグレーション（V2）で入り、アプリの動いている間は変わらない
 * （年 1 回の更新も、新しいマイグレーションとデプロイで入る）。そのため、全件の一覧は最初に 1 回だけ作って覚えておく。
 */
@Service
public class SiteService {

    static final String ATTRIBUTION = "世界遺産のデータ：Wikidata（CC0）／国の名前と大陸：Natural Earth（パブリックドメイン）";

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private volatile Cached cached;

    /** 一覧と、その ETag（中身のハッシュ。変わっていなければ、ブラウザは 304 で同じものを使う） */
    record Cached(SiteCatalog catalog, String etag) {
    }

    SiteService(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    Cached catalog() {
        Cached c = cached;
        if (c == null) {
            SiteCatalog catalog = new SiteCatalog(loadSummaries(), loadCountries(), ATTRIBUTION);
            c = new Cached(catalog, "\"" + sha256(mapper.writeValueAsString(catalog)) + "\"");
            cached = c;
        }
        return c;
    }

    SiteDetail detail(int siteId) {
        SiteSummary s = catalog().catalog().sites().stream().filter(x -> x.id() == siteId).findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
        Map<String, Country> countries = catalog().catalog().countries().stream()
                .collect(Collectors.toMap(Country::code, x -> x));
        var urls = jdbc.sql("SELECT wikipedia_ja_url, wikipedia_en_url FROM sites WHERE id = ?").param(siteId)
                .query((rs, n) -> new String[] {rs.getString(1), rs.getString(2)}).single();
        return new SiteDetail(s.id(), s.nameJa(), s.nameEn(), s.category(), s.inscribedYear(), s.latitude(),
                s.longitude(), s.countryCodes(), "https://whc.unesco.org/en/list/" + s.id(), urls[0], urls[1],
                s.countryCodes().stream().map(countries::get).toList());
    }

    /** 全世界遺産の数（「12 / 1,273 遺産」の分母） */
    public int totalSites() {
        return catalog().catalog().sites().size();
    }

    /** 遺産があるか（投稿やお題で、遺産の番号を確かめるのに使う） */
    public boolean exists(int siteId) {
        return catalog().catalog().sites().stream().anyMatch(s -> s.id() == siteId);
    }

    private List<SiteSummary> loadSummaries() {
        return jdbc.sql("""
                SELECT s.id, s.name_ja, s.name_en, s.category, s.inscribed_year, s.latitude, s.longitude,
                       array_agg(c.country_code ORDER BY c.country_code) AS country_codes
                  FROM sites s JOIN site_countries c ON c.site_id = s.id
                 GROUP BY s.id
                 ORDER BY s.id""")
                .query(SiteService::summary).list();
    }

    private static SiteSummary summary(ResultSet rs, int row) throws SQLException {
        int year = rs.getInt("inscribed_year");
        Integer inscribedYear = rs.wasNull() ? null : year;
        double lat = rs.getDouble("latitude");
        boolean noLocation = rs.wasNull();
        String[] codes = (String[]) rs.getArray("country_codes").getArray();
        return new SiteSummary(rs.getInt("id"), rs.getString("name_ja"), rs.getString("name_en"), rs.getString("category"),
                inscribedYear, noLocation ? null : lat, noLocation ? null : rs.getDouble("longitude"),
                java.util.Arrays.stream(codes).map(String::strip).toList());
    }

    private List<Country> loadCountries() {
        return jdbc.sql("SELECT code, name_ja, name_en, continent FROM countries ORDER BY code")
                .query((rs, n) -> new Country(rs.getString("code").strip(), rs.getString("name_ja"), rs.getString("name_en"),
                        rs.getString("continent")))
                .list();
    }

    private static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
