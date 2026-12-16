package com.example.expensetracker.core.ml;

import android.content.res.AssetManager;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure Java tokenizer mirroring intent_training.ipynb preprocessing 1:1 (regex, padding, OOV).
 */
public class VietnameseTextTokenizer {

    private static final Pattern NORMALIZE_RE =
            Pattern.compile("[^0-9a-zA-Z\\u00C0-\\u024F\\u1E00-\\u1EFF\\s]");
    private static final Pattern MULTI_SPACE_RE = Pattern.compile("\\s+");

    private final int maxLen;
    private final int padIndex;
    private final int oovIndex;
    private final float confidenceThreshold;
    private final List<String> labels;
    private final Map<String, Integer> wordIndex;

    public VietnameseTextTokenizer(VocabConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("VocabConfig cannot be null");
        }
        this.maxLen = config.maxLen > 0 ? config.maxLen : 32;
        this.padIndex = config.padIndex;
        this.oovIndex = config.oovIndex;
        this.confidenceThreshold = config.confidenceThreshold > 0f ? config.confidenceThreshold : 0.65f;
        this.labels = config.labels != null ? Collections.unmodifiableList(config.labels) : Collections.emptyList();
        this.wordIndex = config.wordIndex != null ? Collections.unmodifiableMap(config.wordIndex) : Collections.emptyMap();
    }

    public static VietnameseTextTokenizer fromAssets(AssetManager assets, String assetName) throws IOException {
        try (InputStream is = assets.open(assetName);
             Reader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
            return fromReader(reader);
        }
    }

    public static VietnameseTextTokenizer fromReader(Reader reader) {
        VocabConfig config = new Gson().fromJson(reader, VocabConfig.class);
        return new VietnameseTextTokenizer(config);
    }

    public String normalize(String rawText) {
        if (rawText == null) {
            return "";
        }
        String lower = rawText.toLowerCase(Locale.ROOT);
        String cleaned = NORMALIZE_RE.matcher(lower).replaceAll(" ");
        return MULTI_SPACE_RE.matcher(cleaned).replaceAll(" ").trim();
    }

    public int[] encode(String rawText) {
        int[] ids = new int[maxLen];
        if (padIndex != 0) {
            for (int i = 0; i < maxLen; i++) {
                ids[i] = padIndex;
            }
        }
        String norm = normalize(rawText);
        if (norm.isEmpty()) {
            return ids;
        }
        String[] tokens = norm.split(" ");
        int limit = Math.min(tokens.length, maxLen);
        for (int i = 0; i < limit; i++) {
            Integer idx = wordIndex.get(tokens[i]);
            ids[i] = idx != null ? idx : oovIndex;
        }
        return ids;
    }

    public int getMaxLen() {
        return maxLen;
    }

    public float getConfidenceThreshold() {
        return confidenceThreshold;
    }

    public List<String> getLabels() {
        return labels;
    }

    public String labelAt(int index) {
        if (index < 0 || index >= labels.size()) {
            return "OUT_OF_SCOPE";
        }
        return labels.get(index);
    }

    public static class VocabConfig {
        @SerializedName("version")
        public int version;

        @SerializedName("max_len")
        public int maxLen = 32;

        @SerializedName("pad_index")
        public int padIndex = 0;

        @SerializedName("oov_index")
        public int oovIndex = 1;

        @SerializedName("confidence_threshold")
        public float confidenceThreshold = 0.65f;

        @SerializedName("labels")
        public List<String> labels;

        @SerializedName("word_index")
        public Map<String, Integer> wordIndex;
    }
}
