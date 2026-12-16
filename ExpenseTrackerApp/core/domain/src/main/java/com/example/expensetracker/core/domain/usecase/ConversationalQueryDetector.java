package com.example.expensetracker.core.domain.usecase;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lightweight pre-router that detects open-ended companion queries (greetings, emotions,
 * purchase advice, meal/leisure suggestions) while strictly preserving the 9 statistical
 * financial intents for instant on-device TFLite execution.
 */
public final class ConversationalQueryDetector {

    public enum ConversationType {
        NONE,
        GREETING,
        GRATITUDE_PRAISE,
        EMOTIONAL_SUPPORT,
        PURCHASE_DECISION,
        FOOD_LEISURE_SUGGEST,
        GENERAL_CHAT
    }

    private static final Pattern DIACRITICS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private static final Pattern PURCHASE_PATTERN = Pattern.compile(
            ".*(co nen mua|co nen sam|co nen chi|co nen chot|co nen dat|nen mua khong|"
                    + "mua .* khong|mua .* k\\b|mua .* ko\\b|chot don khong|quat luon khong|co hop ly khong).*"
    );

    private static final Pattern FOOD_LEISURE_PATTERN = Pattern.compile(
            ".*(an gi|uong gi|di dau choi|goi y mon|toi nay an|trua nay an|sang nay an|chieu nay an|mon gi ngon).*"
    );

    private static final Pattern EMOTIONAL_PATTERN = Pattern.compile(
            ".*(met qua|met moi|buon qua|chan qua|ap luc|stress|deadline|chia tay|"
                    + "crush|tam su|ke nghe|xui qua|nan qua|khoc|co don|kiet suc|kho chiu|khong on|tuyet vong).*"
    );

    private static final String[] FINANCIAL_STATS_KEYWORDS = {
            "bao nhieu", "nhieu roi", "het bn", "ton nhieu", "tong chi", "tong thu",
            "han muc", "so du", "bat thuong", "dang ngo", "du bao", "cuoi thang",
            "mi tom", "danh muc", "ton nhat", "top ", "streak", "hoang gia",
            "tho noi", "suc khoe vi", "phan tich hom nay", "chi tieu hom nay",
            "giao dich", "chi qua tay"
    };

    private static final String[] GREETING_KEYWORDS = {
            "xin chao", "chao heo", "chao ban", "chao buoi", "hello", "hi heo",
            "hey heo", "alo heo", "good morning", "good night", "ngu ngon"
    };

    private static final String[] GRATITUDE_KEYWORDS = {
            "cam on", "thank", "tks", "heo gioi", "de thuong", "xin qua", "yeu heo",
            "thuong heo", "tuyet voi", "hay qua heo"
    };

    private ConversationalQueryDetector() {
    }

    public static ConversationType detect(String rawQuery) {
        String norm = normalize(rawQuery);
        if (norm.isEmpty()) {
            return ConversationType.NONE;
        }

        // 1. Purchase advice & food/leisure suggestions take priority unless explicitly asking period totals.
        if (PURCHASE_PATTERN.matcher(norm).matches() && !containsStatsQueryTerms(norm)) {
            return ConversationType.PURCHASE_DECISION;
        }
        if (FOOD_LEISURE_PATTERN.matcher(norm).matches() && !containsStatsQueryTerms(norm)) {
            return ConversationType.FOOD_LEISURE_SUGGEST;
        }

        // 2. Emotional support / venting should feel heard rather than getting stats dumped.
        if (EMOTIONAL_PATTERN.matcher(norm).matches() && !containsStatsQueryTerms(norm)) {
            return ConversationType.EMOTIONAL_SUPPORT;
        }

        // 3. Protect all 9 statistical intents so TFLite handles them offline in < 1ms.
        if (containsStatsQueryTerms(norm)) {
            return ConversationType.NONE;
        }

        // 4. Short greetings & gratitude / praise.
        int wordCount = norm.split(" ").length;
        if (wordCount <= 6) {
            if ("hi".equals(norm) || "hello".equals(norm) || "chao".equals(norm) || "alo".equals(norm)
                    || "hey".equals(norm) || "heo oi".equals(norm)) {
                return ConversationType.GREETING;
            }
            for (String kw : GREETING_KEYWORDS) {
                if (norm.contains(kw)) {
                    return ConversationType.GREETING;
                }
            }
        }
        for (String kw : GRATITUDE_KEYWORDS) {
            if (norm.contains(kw)) {
                return ConversationType.GRATITUDE_PRAISE;
            }
        }

        return ConversationType.NONE;
    }

    static boolean containsStatsQueryTerms(String normalizedQuery) {
        if (normalizedQuery == null || normalizedQuery.isEmpty()) {
            return false;
        }
        for (String kw : FINANCIAL_STATS_KEYWORDS) {
            if (normalizedQuery.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String lowered = raw.toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replaceAll("[?!.,:;\"'()\\[\\]{}]+", " ");
        String decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD);
        String stripped = DIACRITICS.matcher(decomposed).replaceAll("");
        return MULTI_SPACE.matcher(stripped).replaceAll(" ").trim();
    }
}
