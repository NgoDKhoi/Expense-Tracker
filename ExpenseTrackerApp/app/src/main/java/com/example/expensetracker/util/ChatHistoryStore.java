package com.example.expensetracker.util;

import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Lightweight local JSON persistence for up to {@link #MAX_MESSAGES} recent Piggy AI
 * conversation messages inside SharedPreferences (avoids bumping Room DB schema).
 */
@Singleton
public class ChatHistoryStore {

    public static final String KEY_CHAT_HISTORY = "gamification_chat_history_v1";
    public static final int MAX_MESSAGES = 30;
    private static final Type LIST_TYPE = new TypeToken<List<StoredMessage>>() {}.getType();

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    @Inject
    public ChatHistoryStore(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public List<StoredMessage> load() {
        if (prefs == null) {
            return Collections.emptyList();
        }
        String raw = prefs.getString(KEY_CHAT_HISTORY, null);
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        try {
            List<StoredMessage> parsed = gson.fromJson(raw, LIST_TYPE);
            if (parsed == null || parsed.isEmpty()) {
                return Collections.emptyList();
            }
            List<StoredMessage> cleaned = new ArrayList<>();
            for (StoredMessage msg : parsed) {
                if (msg != null && msg.text != null && !msg.text.trim().isEmpty()) {
                    cleaned.add(msg);
                }
            }
            if (cleaned.size() > MAX_MESSAGES) {
                return new ArrayList<>(cleaned.subList(cleaned.size() - MAX_MESSAGES, cleaned.size()));
            }
            return cleaned;
        } catch (JsonSyntaxException ignored) {
            return Collections.emptyList();
        }
    }

    public void save(List<StoredMessage> messages) {
        if (prefs == null) {
            return;
        }
        if (messages == null || messages.isEmpty()) {
            clear();
            return;
        }
        List<StoredMessage> trimmed = messages.size() > MAX_MESSAGES
                ? new ArrayList<>(messages.subList(messages.size() - MAX_MESSAGES, messages.size()))
                : new ArrayList<>(messages);
        String json = gson.toJson(trimmed, LIST_TYPE);
        SharedPreferences.Editor editor = prefs.edit();
        if (editor != null) {
            SharedPreferences.Editor chained = editor.putString(KEY_CHAT_HISTORY, json);
            (chained != null ? chained : editor).apply();
        }
    }

    public void clear() {
        if (prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        if (editor != null) {
            SharedPreferences.Editor chained = editor.remove(KEY_CHAT_HISTORY);
            (chained != null ? chained : editor).apply();
        }
    }

    public static final class StoredMessage {
        public final String text;
        public final boolean isUser;
        public final long timestamp;
        public final String sourceBadge;

        public StoredMessage(String text, boolean isUser, long timestamp, String sourceBadge) {
            this.text = text;
            this.isUser = isUser;
            this.timestamp = timestamp;
            this.sourceBadge = sourceBadge;
        }
    }
}
