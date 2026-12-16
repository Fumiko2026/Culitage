package com.culitage.site;

import com.culitage.site.SiteViews.SiteCatalog;
import com.culitage.site.SiteViews.SiteDetail;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

/** 世界遺産の API。仕様は docs/api/openapi.yaml の sites。ログインしていれば、だれでも読める。 */
@RestController
class SiteController {

    private final SiteService service;

    SiteController(SiteService service) {
        this.service = service;
    }

    /** 全世界遺産と国。ブラウザに 1 日覚えてもらい、変わっていなければ 304（docs/api-design.md の 2.3 節） */
    @GetMapping("/api/sites")
    ResponseEntity<SiteCatalog> list(WebRequest request) {
        SiteService.Cached c = service.catalog();
        if (request.checkNotModified(c.etag())) {
            return null; // 304（Spring が応答を作る）
        }
        return ResponseEntity.ok()
                .eTag(c.etag())
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate())
                .body(c.catalog());
    }

    @GetMapping("/api/sites/{siteId}")
    SiteDetail detail(@PathVariable int siteId) {
        return service.detail(siteId);
    }
}
