package com.example.expensetracker.core.network.ai;

import android.util.Log;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.repository.IAiChatRepository;
import com.example.expensetracker.core.network.BuildConfig;
import com.example.expensetracker.core.network.ai.dto.GeminiRequest;
import com.example.expensetracker.core.network.ai.dto.GeminiResponse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import okhttp3.ResponseBody;
import retrofit2.Response;

@Singleton
public class GeminiChatRepositoryImpl implements IAiChatRepository {

    private static final String TAG = "GeminiChat";
    static final List<String> DEFAULT_MODELS = Collections.unmodifiableList(Arrays.asList(
            "gemini-flash-lite-latest",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.5-flash"
    ));

    private final GeminiApi geminiApi;
    private final String apiKey;
    private final List<String> modelChain;

    @Inject
    public GeminiChatRepositoryImpl(GeminiApi geminiApi) {
        this(geminiApi, BuildConfig.GEMINI_API_KEY, resolveModelChain(BuildConfig.GEMINI_MODEL));
    }

    GeminiChatRepositoryImpl(GeminiApi geminiApi, String apiKey, List<String> modelChain) {
        this.geminiApi = geminiApi;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.modelChain = (modelChain != null && !modelChain.isEmpty())
                ? Collections.unmodifiableList(new ArrayList<>(modelChain))
                : DEFAULT_MODELS;
    }

    static List<String> resolveModelChain(String configuredModel) {
        List<String> chain = new ArrayList<>();
        if (configuredModel != null && !configuredModel.trim().isEmpty()) {
            chain.add(configuredModel.trim());
        }
        for (String fallback : DEFAULT_MODELS) {
            if (!chain.contains(fallback)) {
                chain.add(fallback);
            }
        }
        return chain;
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    public Result<String> sendPrompt(String systemInstruction, String userMessage) {
        return sendConversation(systemInstruction, Collections.emptyList(), userMessage);
    }

    @Override
    public Result<String> sendConversation(String systemInstruction, List<ChatTurn> history, String userMessage) {
        if (!isConfigured()) {
            logWarn("GEMINI_API_KEY is empty in BuildConfig (add GEMINI_API_KEY=... to local.properties).");
            return Result.error("GEMINI_NOT_CONFIGURED", null);
        }

        String lastErrorCode = "NETWORK_ERROR";
        String preferredErrorCode = null;
        Exception lastException = null;

        for (String model : modelChain) {
            boolean disableThinking = model != null && model.startsWith("gemini-2.5");
            try {
                GeminiRequest request = new GeminiRequest(systemInstruction, history, userMessage, disableThinking);
                Response<GeminiResponse> response = geminiApi
                        .generateContent(model, apiKey, request)
                        .execute();

                if (response.isSuccessful() && response.body() != null) {
                    String text = response.body().firstText();
                    if (text != null && !text.trim().isEmpty()) {
                        return Result.success(text.trim());
                    }
                    logWarn("Model " + model + " returned EMPTY_RESPONSE");
                    lastErrorCode = "EMPTY_RESPONSE";
                    continue;
                }

                int code = response.code();
                lastErrorCode = "HTTP_" + code;
                if (code == 429 || (code == 503 && !"HTTP_429".equals(preferredErrorCode))) {
                    preferredErrorCode = lastErrorCode;
                }
                String snippet = readErrorSnippet(response.errorBody());
                logWarn("Model " + model + " failed: " + lastErrorCode + (snippet.isEmpty() ? "" : " -> " + snippet));

                if (code == 401 || code == 403) {
                    return Result.error(lastErrorCode, null);
                }
                if (!shouldRetryHttpCode(code)) {
                    return Result.error(lastErrorCode, null);
                }
            } catch (Exception e) {
                lastErrorCode = "NETWORK_ERROR";
                lastException = e;
                logWarn("Model " + model + " threw exception: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }

        return Result.error(preferredErrorCode != null ? preferredErrorCode : lastErrorCode, lastException);
    }

    private static boolean shouldRetryHttpCode(int code) {
        return code == 400 || code == 404 || code == 429 || code >= 500;
    }

    private static String readErrorSnippet(ResponseBody errorBody) {
        if (errorBody == null) {
            return "";
        }
        try {
            String raw = errorBody.string();
            if (raw == null) {
                return "";
            }
            String compact = raw.replaceAll("\\s+", " ").trim();
            return compact.length() > 240 ? compact.substring(0, 240) + "..." : compact;
        } catch (Exception ignored) {
            return "";
        }
    }

    private static void logWarn(String message) {
        try {
            Log.w(TAG, message);
        } catch (Throwable ignored) {
            // Safe no-op in pure JVM unit tests where android.util.Log is not mocked.
        }
    }
}
