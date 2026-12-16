package com.culitage.site;

import java.util.List;

/** 世界遺産の API の応答（docs/api/openapi.yaml の SiteSummary、SiteDetail、Country、SiteCatalog）。 */
public final class SiteViews {

    private SiteViews() {
    }

    public record Country(String code, String nameJa, String nameEn, String continent) {
    }

    public record SiteSummary(int id, String nameJa, String nameEn, String category, Integer inscribedYear,
            Double latitude, Double longitude, List<String> countryCodes) {
    }

    public record SiteDetail(int id, String nameJa, String nameEn, String category, Integer inscribedYear,
            Double latitude, Double longitude, List<String> countryCodes, String unescoUrl, String wikipediaJaUrl,
            String wikipediaEnUrl, List<Country> countries) {
    }

    public record SiteCatalog(List<SiteSummary> sites, List<Country> countries, String attribution) {
    }
}
