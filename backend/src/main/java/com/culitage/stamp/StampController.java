package com.culitage.stamp;

import com.culitage.brigade.BrigadeAccess;
import com.culitage.security.AppUser;
import com.culitage.site.SiteService;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * スタンプと地図の色（FR-MAP-01、02、04、05）。スタンプは表を作らず、投稿から毎回数える（docs/db-design.md の 3.4 節）。
 * 投稿がすべて消えた遺産のスタンプは、数えなくなるので消える。団員だけが見られる。
 */
@RestController
class StampController {

    record Stamp(int siteId, OffsetDateTime firstPostedAt, int postCount) {
    }

    record StampMap(List<Stamp> stamps, List<String> countryCodes, int stampCount, int countryCount, int totalSites) {
    }

    private final JdbcClient jdbc;
    private final BrigadeAccess access;
    private final SiteService sites;

    StampController(JdbcClient jdbc, BrigadeAccess access, SiteService sites) {
        this.jdbc = jdbc;
        this.access = access;
        this.sites = sites;
    }

    @GetMapping("/api/brigades/{brigadeId}/stamps")
    StampMap stamps(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId) {
        access.requireMember(brigadeId, me.id());
        List<Stamp> stamps = jdbc.sql("""
                SELECT site_id, min(created_at) AS first_posted_at, count(*) AS post_count
                  FROM posts WHERE brigade_id = ?
                 GROUP BY site_id
                 ORDER BY min(created_at), site_id""")
                .param(brigadeId)
                .query((rs, n) -> new Stamp(rs.getInt("site_id"), rs.getObject("first_posted_at", OffsetDateTime.class),
                        rs.getInt("post_count")))
                .list();
        List<String> countries = jdbc.sql("""
                SELECT DISTINCT sc.country_code FROM posts p JOIN site_countries sc USING (site_id)
                 WHERE p.brigade_id = ? ORDER BY sc.country_code""")
                .param(brigadeId).query((rs, n) -> rs.getString(1).strip()).list();
        return new StampMap(stamps, countries, stamps.size(), countries.size(), sites.totalSites());
    }
}
