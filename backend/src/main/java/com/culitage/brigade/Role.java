package com.culitage.brigade;

/** 旅団での役割。DB と API では小文字（leader、member）。 */
public enum Role {
    LEADER, MEMBER;

    public static Role of(String value) {
        return valueOf(value.toUpperCase(java.util.Locale.ROOT));
    }

    @com.fasterxml.jackson.annotation.JsonValue
    public String json() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
