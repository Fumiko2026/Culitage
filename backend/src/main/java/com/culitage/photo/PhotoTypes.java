package com.culitage.photo;

import java.util.Arrays;
import java.util.Set;

/**
 * 受け付ける写真の形式とサイズ（FR-POST-06）と、先頭バイト（マジックナンバー）の確認（docs/api-design.md の 4.1 節）。
 * SVG や HTML は受け付けない。
 */
final class PhotoTypes {

    static final long MAX_BYTES = 10L * 1024 * 1024;
    /** 確認に読む先頭のバイト数 */
    static final int HEAD_BYTES = 16;
    static final Set<String> CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private PhotoTypes() {
    }

    /** 先頭バイトが、申告した形式と合うか */
    static boolean matches(String contentType, byte[] head) {
        return switch (contentType) {
            case "image/jpeg" -> startsWith(head, 0, 0xFF, 0xD8, 0xFF);
            case "image/png" -> startsWith(head, 0, 0x89, 0x50, 0x4E, 0x47);
            case "image/webp" -> startsWith(head, 0, 'R', 'I', 'F', 'F') && startsWith(head, 8, 'W', 'E', 'B', 'P');
            default -> false;
        };
    }

    private static boolean startsWith(byte[] data, int offset, int... expected) {
        if (data.length < offset + expected.length) {
            return false;
        }
        int[] actual = new int[expected.length];
        for (int i = 0; i < expected.length; i++) {
            actual[i] = data[offset + i] & 0xFF;
        }
        return Arrays.equals(actual, expected);
    }
}
