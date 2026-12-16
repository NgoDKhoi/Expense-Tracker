package com.example.expensetracker.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.SharedPreferences;

import com.example.expensetracker.util.ChatHistoryStore.StoredMessage;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatHistoryStoreTest {

    private Map<String, String> backingMap;
    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;
    private ChatHistoryStore store;

    @Before
    public void setUp() {
        backingMap = new HashMap<>();
        prefs = mock(SharedPreferences.class);
        editor = mock(SharedPreferences.Editor.class);
        when(prefs.edit()).thenReturn(editor);
        when(prefs.getString(anyString(), any())).thenAnswer(inv -> {
            String k = inv.getArgument(0);
            String def = inv.getArgument(1);
            return backingMap.containsKey(k) ? backingMap.get(k) : def;
        });
        when(editor.putString(anyString(), anyString())).thenAnswer(inv -> {
            backingMap.put(inv.getArgument(0), inv.getArgument(1));
            return editor;
        });
        when(editor.remove(anyString())).thenAnswer(inv -> {
            backingMap.remove(inv.getArgument(0));
            return editor;
        });

        store = new ChatHistoryStore(prefs);
    }

    @Test
    public void saveAndLoad_persistsMessagesAndCapsAtThirtyEntries() {
        List<StoredMessage> input = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            input.add(new StoredMessage("Msg " + i, i % 2 == 0, 1000L + i, i % 2 == 0 ? null : "💬 Offline Buddy"));
        }

        store.save(input);
        verify(editor).putString(eq(ChatHistoryStore.KEY_CHAT_HISTORY), anyString());

        List<StoredMessage> loaded = store.load();
        assertEquals(ChatHistoryStore.MAX_MESSAGES, loaded.size());
        assertEquals("Msg 10", loaded.get(0).text);
        assertEquals("Msg 39", loaded.get(29).text);
        assertEquals("💬 Offline Buddy", loaded.get(29).sourceBadge);
    }

    @Test
    public void load_handlesCorruptJsonGracefullyAndClearRemovesData() {
        backingMap.put(ChatHistoryStore.KEY_CHAT_HISTORY, "{not-valid-json");
        assertTrue(store.load().isEmpty());

        List<StoredMessage> input = new ArrayList<>();
        input.add(new StoredMessage("Hello", true, 500L, null));
        store.save(input);
        assertEquals(1, store.load().size());

        store.clear();
        assertTrue(store.load().isEmpty());
    }
}
