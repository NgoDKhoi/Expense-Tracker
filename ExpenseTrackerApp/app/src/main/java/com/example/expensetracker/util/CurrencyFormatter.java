package com.example.expensetracker.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.repository.IExchangeRateRepository;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * The display currency (₫, $, €) and its exchange rate.
 * Every amount in the app is stored in VND. Only two places convert:
 * showing an amount ({@link #formatFull}, {@link #formatCompact}, {@link #toDisplay})
 * and reading what the user typed ({@link #toVnd}).
 */
public final class CurrencyFormatter {

    public static final String PREFS_NAME = "expense_tracker_prefs";
    public static final String KEY_CURRENCY_SYMBOL = "pref_currency_symbol";
    public static final String SYMBOL_VND = "₫";
    public static final String SYMBOL_USD = "$";
    public static final String SYMBOL_EUR = "€";

    // VND per 1 unit, cached from the rate API.
    private static final String KEY_VND_PER_USD = "rate_vnd_per_usd";
    private static final String KEY_VND_PER_EUR = "rate_vnd_per_eur";
    private static final String KEY_RATES_UPDATED_AT = "rate_updated_at";
    // Used until the first successful download (rates of 29/11/2026).
    static final double FALLBACK_VND_PER_USD = 25_831;
    static final double FALLBACK_VND_PER_EUR = 28_273;
    static final long RATE_MAX_AGE_MS = 24L * 60 * 60 * 1000;

    private CurrencyFormatter() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getSymbol(Context context) {
        if (context == null) {
            return SYMBOL_VND;
        }
        return getSymbol(prefs(context));
    }

    public static String getSymbol(SharedPreferences sharedPrefs) {
        if (sharedPrefs == null) {
            return SYMBOL_VND;
        }
        String symbol = sharedPrefs.getString(KEY_CURRENCY_SYMBOL, SYMBOL_VND);
        return (symbol == null || symbol.trim().isEmpty()) ? SYMBOL_VND : symbol.trim();
    }

    public static void setSymbol(Context context, String symbol) {
        if (context == null || symbol == null || symbol.trim().isEmpty()) {
            return;
        }
        prefs(context).edit().putString(KEY_CURRENCY_SYMBOL, symbol.trim()).apply();
    }

    // --- rates ---

    /** VND for 1 unit of the currency shown by this symbol; 1 for ₫ or an unknown symbol. */
    public static double vndPerUnit(Context context, String symbol) {
        return vndPerUnit(context != null ? prefs(context) : null, symbol);
    }

    public static double vndPerUnit(SharedPreferences sharedPrefs, String symbol) {
        if (SYMBOL_USD.equals(symbol)) return readRate(sharedPrefs, KEY_VND_PER_USD, FALLBACK_VND_PER_USD);
        if (SYMBOL_EUR.equals(symbol)) return readRate(sharedPrefs, KEY_VND_PER_EUR, FALLBACK_VND_PER_EUR);
        return 1;
    }

    private static double readRate(SharedPreferences sharedPrefs, String key, double fallback) {
        if (sharedPrefs == null) return fallback;
        double stored = Double.longBitsToDouble(sharedPrefs.getLong(key, Double.doubleToRawLongBits(fallback)));
        return stored > 0 ? stored : fallback;
    }

    /** Epoch millis of the last downloaded rates; 0 = still on the built-in fallback. */
    public static long getRatesUpdatedAt(Context context) {
        return context == null ? 0 : prefs(context).getLong(KEY_RATES_UPDATED_AT, 0);
    }

    /** Downloads rates in the background when they are older than a day (or always when force). */
    public static void refreshRatesIfStale(Context context, IExchangeRateRepository repository, Executor executor, boolean force) {
        Context app = context.getApplicationContext();
        if (!force && System.currentTimeMillis() - getRatesUpdatedAt(app) < RATE_MAX_AGE_MS) return;
        executor.execute(() -> {
            Result<Map<String, Double>> result = repository.fetchVndPerUnit();
            Map<String, Double> rates = result.getData();
            if (!result.isSuccess() || rates == null || !rates.containsKey("USD") || !rates.containsKey("EUR")) {
                Log.w("CurrencyFormatter", "Rate refresh failed: " + result.getMessage());
                return;
            }
            prefs(app).edit()
                    .putLong(KEY_VND_PER_USD, Double.doubleToRawLongBits(rates.get("USD")))
                    .putLong(KEY_VND_PER_EUR, Double.doubleToRawLongBits(rates.get("EUR")))
                    .putLong(KEY_RATES_UPDATED_AT, System.currentTimeMillis())
                    .apply();
        });
    }

    // --- converting ---

    /** A stored VND amount in the display currency. */
    public static double toDisplay(Context context, double vnd) {
        return vnd / vndPerUnit(context, getSymbol(context));
    }

    /** What the user typed (in the display currency) as VND, rounded to whole đồng. */
    public static double toVnd(Context context, double displayAmount) {
        return toVndWithRate(displayAmount, vndPerUnit(context, getSymbol(context)));
    }

    static double toVndWithRate(double displayAmount, double vndPerUnit) {
        return Math.round(displayAmount * vndPerUnit);
    }

    /** A VND amount as plain text for an input box in the display currency, e.g. "50000" or "1.92". */
    public static String formatInput(Context context, double vnd) {
        return formatPlain(toDisplay(context, vnd));
    }

    static String formatPlain(double amount) {
        double rounded = Math.round(amount * 100) / 100.0;
        if (rounded == Math.floor(rounded)) return String.valueOf((long) rounded);
        return String.valueOf(rounded);
    }

    /** "0 $": hint for an amount input box. */
    public static String inputHint(Context context) {
        return "0 " + getSymbol(context);
    }

    // --- formatting a stored VND amount ---

    public static String formatFull(Context context, double amount) {
        return formatFullWithSymbol(toDisplay(context, amount), getSymbol(context));
    }

    public static String formatCompact(Context context, double amount) {
        return formatCompactWithSymbol(toDisplay(context, amount), getSymbol(context));
    }

    /** Formats an amount already in the given currency (no conversion). */
    public static String formatFullWithSymbol(double amount, String symbol) {
        String safeSymbol = (symbol == null || symbol.trim().isEmpty()) ? SYMBOL_VND : symbol.trim();
        NumberFormat formatter = NumberFormat.getNumberInstance(Locale.US);
        formatter.setMinimumFractionDigits(0);
        formatter.setMaximumFractionDigits(2);
        return formatter.format(amount) + " " + safeSymbol;
    }

    /** Formats an amount already in the given currency (no conversion). */
    public static String formatCompactWithSymbol(double amount, String symbol) {
        String safeSymbol = (symbol == null || symbol.trim().isEmpty()) ? SYMBOL_VND : symbol.trim();
        double abs = Math.abs(amount);
        String prefix = amount < 0 ? "-" : "";
        if (abs >= 1_000_000_000) {
            return prefix + String.format(Locale.US, "%.1fB %s", abs / 1_000_000_000.0, safeSymbol);
        } else if (abs >= 1_000_000) {
            return prefix + String.format(Locale.US, "%.1fM %s", abs / 1_000_000.0, safeSymbol);
        } else if (abs >= 1_000) {
            return prefix + String.format(Locale.US, "%.1fK %s", abs / 1_000.0, safeSymbol);
        } else {
            return formatFullWithSymbol(amount, safeSymbol);
        }
    }
}
