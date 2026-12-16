package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.model.CategoryModel;

import java.text.Normalizer;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure Java entity extractor for Vietnamese financial queries (time ranges and categories).
 */
public final class VietnameseEntityExtractor {

    public enum TimeRange {
        TODAY,
        YESTERDAY,
        THIS_WEEK,
        LAST_WEEK,
        THIS_MONTH,
        LAST_MONTH,
        ALL_TIME
    }

    private static final Pattern NON_WORD_PATTERN =
            Pattern.compile("[^0-9a-zA-Z\\u00C0-\\u024F\\u1E00-\\u1EFF\\s]");
    private static final Pattern MULTI_SPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");

    private static final Map<String, String> ALIAS_TO_CATEGORY = new LinkedHashMap<>();

    static {
        ALIAS_TO_CATEGORY.put("tra sua", "Drink");
        ALIAS_TO_CATEGORY.put("ca phe", "Drink");
        ALIAS_TO_CATEGORY.put("cafe", "Drink");
        ALIAS_TO_CATEGORY.put("coffee", "Drink");
        ALIAS_TO_CATEGORY.put("nuoc uong", "Drink");
        ALIAS_TO_CATEGORY.put("do uong", "Drink");
        ALIAS_TO_CATEGORY.put("drink", "Drink");

        ALIAS_TO_CATEGORY.put("an uong", "Food");
        ALIAS_TO_CATEGORY.put("an trua", "Food");
        ALIAS_TO_CATEGORY.put("an sang", "Food");
        ALIAS_TO_CATEGORY.put("an toi", "Food");
        ALIAS_TO_CATEGORY.put("do an", "Food");
        ALIAS_TO_CATEGORY.put("pho", "Food");
        ALIAS_TO_CATEGORY.put("bun", "Food");
        ALIAS_TO_CATEGORY.put("com", "Food");
        ALIAS_TO_CATEGORY.put("food", "Food");

        ALIAS_TO_CATEGORY.put("xang xe", "Transport");
        ALIAS_TO_CATEGORY.put("xang", "Transport");
        ALIAS_TO_CATEGORY.put("grab", "Transport");
        ALIAS_TO_CATEGORY.put("be", "Transport");
        ALIAS_TO_CATEGORY.put("di chuyen", "Transport");
        ALIAS_TO_CATEGORY.put("xe buyt", "Transport");
        ALIAS_TO_CATEGORY.put("taxi", "Transport");
        ALIAS_TO_CATEGORY.put("transport", "Transport");

        ALIAS_TO_CATEGORY.put("dien nuoc", "Utilities");
        ALIAS_TO_CATEGORY.put("tien dien", "Utilities");
        ALIAS_TO_CATEGORY.put("tien nuoc", "Utilities");
        ALIAS_TO_CATEGORY.put("hoa don", "Utilities");
        ALIAS_TO_CATEGORY.put("wifi", "Utilities");
        ALIAS_TO_CATEGORY.put("internet", "Utilities");
        ALIAS_TO_CATEGORY.put("utilities", "Utilities");

        ALIAS_TO_CATEGORY.put("mua sam", "Shopping");
        ALIAS_TO_CATEGORY.put("shopee", "Shopping");
        ALIAS_TO_CATEGORY.put("lazada", "Shopping");
        ALIAS_TO_CATEGORY.put("tiktok shop", "Shopping");
        ALIAS_TO_CATEGORY.put("quan ao", "Shopping");
        ALIAS_TO_CATEGORY.put("shopping", "Shopping");

        ALIAS_TO_CATEGORY.put("xem phim", "Entertainment");
        ALIAS_TO_CATEGORY.put("giai tri", "Entertainment");
        ALIAS_TO_CATEGORY.put("game", "Entertainment");
        ALIAS_TO_CATEGORY.put("du lich", "Entertainment");
        ALIAS_TO_CATEGORY.put("entertainment", "Entertainment");

        ALIAS_TO_CATEGORY.put("y te", "Health");
        ALIAS_TO_CATEGORY.put("suc khoe", "Health");
        ALIAS_TO_CATEGORY.put("thuoc", "Health");
        ALIAS_TO_CATEGORY.put("kham benh", "Health");
        ALIAS_TO_CATEGORY.put("health", "Health");

        ALIAS_TO_CATEGORY.put("giao duc", "Education");
        ALIAS_TO_CATEGORY.put("hoc phi", "Education");
        ALIAS_TO_CATEGORY.put("sach", "Education");
        ALIAS_TO_CATEGORY.put("education", "Education");

        ALIAS_TO_CATEGORY.put("luong", "Salary");
        ALIAS_TO_CATEGORY.put("thuong", "Bonus");
        ALIAS_TO_CATEGORY.put("dau tu", "Investment");
    }

    private VietnameseEntityExtractor() {
    }

    public static String normalizeQuery(String query) {
        if (query == null) {
            return "";
        }
        String lower = query.toLowerCase(Locale.ROOT);
        String cleaned = NON_WORD_PATTERN.matcher(lower).replaceAll(" ");
        return MULTI_SPACE_PATTERN.matcher(cleaned).replaceAll(" ").trim();
    }

    public static String stripAccents(String input) {
        if (input == null) {
            return "";
        }
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD);
        String noMarks = COMBINING_MARKS.matcher(normalized).replaceAll("");
        String replaced = noMarks.replace('đ', 'd').replace('Đ', 'D');
        String cleaned = NON_WORD_PATTERN.matcher(replaced.toLowerCase(Locale.ROOT)).replaceAll(" ");
        return MULTI_SPACE_PATTERN.matcher(cleaned).replaceAll(" ").trim();
    }

    public static TimeRange extractTimeRange(String rawQuery, TimeRange defaultRange) {
        String ascii = stripAccents(rawQuery);
        if (ascii.isEmpty()) {
            return defaultRange;
        }
        if (containsAny(ascii, "hom qua", "bua qua")) {
            return TimeRange.YESTERDAY;
        }
        if (containsAny(ascii, "hom nay", "hnay", "bua nay", "ngay nay", "sang gio")) {
            return TimeRange.TODAY;
        }
        if (containsAny(ascii, "tuan truoc", "tuan roi", "tuan vua roi")) {
            return TimeRange.LAST_WEEK;
        }
        if (containsAny(ascii, "tuan nay", "tuan qua", "7 ngay")) {
            return TimeRange.THIS_WEEK;
        }
        if (containsAny(ascii, "thang truoc", "thang roi", "thang vua roi")) {
            return TimeRange.LAST_MONTH;
        }
        if (containsAny(ascii, "thang nay", "thang qua", "dau thang", "30 ngay")) {
            return TimeRange.THIS_MONTH;
        }
        if (containsAny(ascii, "tat ca", "toan bo", "tu truoc den nay")) {
            return TimeRange.ALL_TIME;
        }
        return defaultRange;
    }

    public static String extractCategory(String rawQuery, List<CategoryModel> categories) {
        String asciiQuery = " " + stripAccents(rawQuery) + " ";
        if (asciiQuery.trim().isEmpty()) {
            return null;
        }

        if (categories != null) {
            for (CategoryModel cat : categories) {
                if (cat == null || cat.isDeleted() || cat.getName() == null) {
                    continue;
                }
                String asciiName = stripAccents(cat.getName());
                if (!asciiName.isEmpty() && containsWholePhrase(asciiQuery, asciiName)) {
                    return cat.getName();
                }
            }
        }

        for (Map.Entry<String, String> entry : ALIAS_TO_CATEGORY.entrySet()) {
            if (containsWholePhrase(asciiQuery, entry.getKey())) {
                String canonical = entry.getValue();
                if (categories != null && !categories.isEmpty()) {
                    for (CategoryModel cat : categories) {
                        if (cat != null && !cat.isDeleted() && cat.getName() != null
                                && cat.getName().equalsIgnoreCase(canonical)) {
                            return cat.getName();
                        }
                    }
                    if ("Drink".equals(canonical)) {
                        for (CategoryModel cat : categories) {
                            if (cat != null && !cat.isDeleted() && "Food".equalsIgnoreCase(cat.getName())) {
                                return cat.getName();
                            }
                        }
                    }
                }
                return canonical;
            }
        }
        return null;
    }

    public static String timeRangeLabel(TimeRange range) {
        if (range == null) {
            return "tháng này";
        }
        switch (range) {
            case TODAY:
                return "hôm nay";
            case YESTERDAY:
                return "hôm qua";
            case THIS_WEEK:
                return "tuần này";
            case LAST_WEEK:
                return "tuần trước";
            case THIS_MONTH:
                return "tháng này";
            case LAST_MONTH:
                return "tháng trước";
            case ALL_TIME:
            default:
                return "toàn bộ thời gian";
        }
    }

    /**
     * Returns [startInclusiveMillis, endInclusiveMillis] using {@link Calendar} (API 24+ safe).
     */
    public static long[] resolveRangeBoundsMillis(TimeRange range, long nowMillis) {
        TimeRange safeRange = range != null ? range : TimeRange.THIS_MONTH;
        if (safeRange == TimeRange.ALL_TIME) {
            return new long[]{0L, Long.MAX_VALUE};
        }

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMillis);

        switch (safeRange) {
            case TODAY:
                return dayBounds(cal);

            case YESTERDAY:
                cal.add(Calendar.DAY_OF_MONTH, -1);
                return dayBounds(cal);

            case THIS_WEEK: {
                Calendar start = (Calendar) cal.clone();
                start.setFirstDayOfWeek(Calendar.MONDAY);
                start.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
                setStartOfDay(start);
                Calendar end = (Calendar) start.clone();
                end.add(Calendar.DAY_OF_MONTH, 6);
                setEndOfDay(end);
                return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
            }

            case LAST_WEEK: {
                Calendar start = (Calendar) cal.clone();
                start.setFirstDayOfWeek(Calendar.MONDAY);
                start.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
                start.add(Calendar.WEEK_OF_YEAR, -1);
                setStartOfDay(start);
                Calendar end = (Calendar) start.clone();
                end.add(Calendar.DAY_OF_MONTH, 6);
                setEndOfDay(end);
                return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
            }

            case LAST_MONTH: {
                cal.add(Calendar.MONTH, -1);
                return monthBounds(cal);
            }

            case THIS_MONTH:
            default:
                return monthBounds(cal);
        }
    }

    private static long[] dayBounds(Calendar cal) {
        Calendar start = (Calendar) cal.clone();
        setStartOfDay(start);
        Calendar end = (Calendar) cal.clone();
        setEndOfDay(end);
        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
    }

    private static long[] monthBounds(Calendar cal) {
        Calendar start = (Calendar) cal.clone();
        start.set(Calendar.DAY_OF_MONTH, 1);
        setStartOfDay(start);
        Calendar end = (Calendar) cal.clone();
        end.set(Calendar.DAY_OF_MONTH, end.getActualMaximum(Calendar.DAY_OF_MONTH));
        setEndOfDay(end);
        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
    }

    private static void setStartOfDay(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
    }

    private static void setEndOfDay(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
    }

    private static boolean containsAny(String ascii, String... phrases) {
        for (String phrase : phrases) {
            if (ascii.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWholePhrase(String paddedAsciiQuery, String phrase) {
        return paddedAsciiQuery.contains(" " + phrase + " ");
    }
}
