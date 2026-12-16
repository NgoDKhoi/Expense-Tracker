package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.model.FinancialIntent;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lightweight pre-router that detects open-ended companion queries (greetings, emotions,
 * purchase/what-if advice, meal/leisure suggestions), fast-path loan queries, and short
 * Messenger-style metric safety fallbacks while preserving statistical intents for local TFLite.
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

    private static final Pattern WHAT_IF_SPEND_PATTERN = Pattern.compile(
            ".*(tieu them|xai them|chi them|mua them|an them|uong them|lo tieu|lo xai|lo chi|"
                    + "dinh tieu|dinh chi|dinh mua|sap mua|tinh mua|tinh chi|tinh tieu|tinh xai).*"
    );

    private static final Pattern MONEY_AMOUNT_PATTERN = Pattern.compile(
            ".*\\b\\d+(?:[.,]\\d+)?\\s*(k|nghin|ngan|canh|tr|trieu|cu|xi|lit|chai)\\b.*"
    );

    private static final String[] SPEND_DECISION_HINTS = {
            "tieu", "xai", "chi", "mua", "an", "uong", "dat", "ship", "order", "gia", "sao",
            "chot", "nha", "ne", "dc", "duoc", "khong", "ko", "hok", "them"
    };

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
            "giao dich", "chi qua tay", "ai dang no", "ky gui"
    };

    private static final String[] LOANS_KEYWORDS = {
            "ai dang no", "ai no", "dang no", "cho muon", "muon ai", "ai muon",
            "ai dang muon", "dang muon", "muon tien",
            "vay ai", "ai vay", "ky gui", "no nan", "doi no", "con no", "chu no",
            "qua han", "tien no", "khoan no", "chua tra"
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

        // 1. Purchase & hypothetical "what-if" spending advice take priority unless asking period stats.
        if (!containsStatsQueryTerms(norm)) {
            if (PURCHASE_PATTERN.matcher(norm).matches()
                    || WHAT_IF_SPEND_PATTERN.matcher(norm).matches()
                    || isShortAmountSpendProposal(norm)) {
                return ConversationType.PURCHASE_DECISION;
            }
            if (FOOD_LEISURE_PATTERN.matcher(norm).matches()) {
                return ConversationType.FOOD_LEISURE_SUGGEST;
            }
            if (EMOTIONAL_PATTERN.matcher(norm).matches()) {
                return ConversationType.EMOTIONAL_SUPPORT;
            }
        }

        // 2. Protect all statistical intents so TFLite handles them offline in < 1ms.
        if (containsStatsQueryTerms(norm)) {
            return ConversationType.NONE;
        }

        // 3. Short greetings & gratitude / praise.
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

    public static boolean isLoansQuery(String rawQuery) {
        String norm = normalize(rawQuery);
        if (norm.isEmpty()) {
            return false;
        }
        for (String kw : LOANS_KEYWORDS) {
            if (norm.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Safety net for short 2-6 word Messenger queries when the 9-class TFLite classifier
     * is uncertain or predicts OUT_OF_SCOPE. Returns null when no strong metric signal exists.
     */
    public static FinancialIntent detectShortMetricFallback(String rawQuery) {
        String norm = normalize(rawQuery);
        if (norm.isEmpty()) {
            return null;
        }
        if (isLoansQuery(norm)) {
            return FinancialIntent.QUERY_LOANS;
        }
        int wordCount = norm.split(" ").length;
        if (wordCount > 6) {
            return null;
        }
        if (norm.contains("bat thuong") || norm.contains("dang ngo") || norm.contains("anomaly")) {
            return FinancialIntent.CHECK_ANOMALY;
        }
        if (norm.contains("du bao") || norm.contains("mi tom") || norm.contains("cuoi thang")) {
            return FinancialIntent.FORECAST_MONTH_END;
        }
        if (norm.contains("top 1") || norm.contains("ton nhat") || norm.contains("nhieu nhat") || norm.contains("muc nao")) {
            return FinancialIntent.QUERY_TOP_CATEGORY;
        }
        if (norm.contains("streak") || norm.contains("chuoi") || norm.contains("hoang gia")) {
            return FinancialIntent.STREAK_ADVICE;
        }
        if (norm.contains("so du") || norm.contains("vi con") || norm.contains("suc khoe vi")
                || "con tien khong".equals(norm) || "con tien ko".equals(norm)) {
            return FinancialIntent.WALLET_HEALTH;
        }
        if ((norm.contains("thang nay") || norm.contains("tuan nay") || norm.contains("nam nay")
                || norm.contains("thang truoc") || norm.contains("tuan truoc"))
                && (norm.contains("nhieu") || norm.contains("bn") || norm.contains("tong")
                || norm.contains("thu") || norm.contains("chi") || norm.contains("het") || norm.contains("du"))) {
            return FinancialIntent.QUERY_PERIOD_TOTAL;
        }
        if ((norm.contains("nay het") || norm.contains("hom nay") || norm.contains("lo chua")
                || norm.contains("vuot han muc") || norm.contains("con bao nhieu") || norm.contains("con du"))
                && !norm.contains("thang") && !norm.contains("tuan") && !norm.contains("nam")) {
            return FinancialIntent.QUERY_TODAY_SUMMARY;
        }
        return null;
    }

    private static boolean isShortAmountSpendProposal(String norm) {
        int wordCount = norm.split(" ").length;
        if (wordCount > 12 || !MONEY_AMOUNT_PATTERN.matcher(norm).matches()) {
            return false;
        }
        for (String hint : SPEND_DECISION_HINTS) {
            if (norm.contains(hint)) {
                return true;
            }
        }
        return false;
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
