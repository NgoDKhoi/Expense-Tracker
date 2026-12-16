package com.example.expensetracker.core.network.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.network.ai.dto.GeminiRequest;
import com.example.expensetracker.core.network.ai.dto.GeminiRequest.Content;
import com.example.expensetracker.core.network.ai.dto.GeminiResponse;

import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import retrofit2.Call;
import retrofit2.Response;

public class GeminiChatRepositoryTest {

    @Test
    public void normalizeContents_dropsLeadingModelMergesSameRoleAndCapsHistoryAtTen() {
        List<ChatTurn> dirtyHistory = Arrays.asList(
                new ChatTurn(ChatTurn.ROLE_MODEL, "Lời chào mở đầu nên bỏ qua", 1L),
                new ChatTurn(ChatTurn.ROLE_USER, "Hôm nay mệt quá", 2L),
                new ChatTurn(ChatTurn.ROLE_USER, "Lại còn kẹt deadline nữa", 3L),
                new ChatTurn(ChatTurn.ROLE_MODEL, "Ôm bồ cái nè, nghỉ xíu đi!", 4L),
                new ChatTurn(ChatTurn.ROLE_MODEL, "Nhớ uống nước nha.", 5L)
        );

        GeminiRequest req = new GeminiRequest("System prompt", dirtyHistory, "Chắc mua ly trà sữa");
        List<Content> contents = req.contents;

        assertEquals(3, contents.size());
        assertEquals("user", contents.get(0).role);
        assertTrue(contents.get(0).parts.get(0).text.contains("Hôm nay mệt quá\nLại còn kẹt deadline nữa"));
        assertEquals("model", contents.get(1).role);
        assertTrue(contents.get(1).parts.get(0).text.contains("Ôm bồ cái nè, nghỉ xíu đi!\nNhớ uống nước nha."));
        assertEquals("user", contents.get(2).role);
        assertEquals("Chắc mua ly trà sữa", contents.get(2).parts.get(0).text);

        assertNotNull(req.generationConfig);
        assertEquals(GeminiRequest.DEFAULT_TEMPERATURE, req.generationConfig.temperature, 0.001f);
        assertEquals(GeminiRequest.DEFAULT_MAX_OUTPUT_TOKENS, req.generationConfig.maxOutputTokens);
    }

    @Test
    public void normalizeContents_neverDuplicatesTrailingUserMessageAndCapsLongHistory() {
        List<ChatTurn> longHistory = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            longHistory.add(new ChatTurn(
                    i % 2 == 0 ? ChatTurn.ROLE_USER : ChatTurn.ROLE_MODEL,
                    "Turn " + i,
                    i
            ));
        }
        longHistory.add(new ChatTurn(ChatTurn.ROLE_USER, "Câu hỏi cuối", 99L));

        List<Content> contents = GeminiRequest.normalizeContents(longHistory, "Câu hỏi cuối");
        assertTrue(contents.size() <= GeminiRequest.MAX_HISTORY_TURNS);
        assertEquals("user", contents.get(0).role);
        assertEquals("user", contents.get(contents.size() - 1).role);
        assertEquals("Câu hỏi cuối", contents.get(contents.size() - 1).parts.get(0).text);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sendConversation_buildsMultiTurnRequestWhenConfigured() throws Exception {
        GeminiApi api = mock(GeminiApi.class);
        Call<GeminiResponse> call = mock(Call.class);
        when(api.generateContent(anyString(), any(GeminiRequest.class))).thenReturn(call);
        when(call.execute()).thenReturn(Response.success(new GeminiResponse()));

        GeminiChatRepositoryImpl repo = new GeminiChatRepositoryImpl(api);
        List<ChatTurn> history = Arrays.asList(
                new ChatTurn(ChatTurn.ROLE_USER, "Hi Heo", 1L),
                new ChatTurn(ChatTurn.ROLE_MODEL, "Chào bồ nha", 2L)
        );

        Result<String> res = repo.sendConversation("Bạn thân tinh tế", history, "Mệt quá");
        if (repo.isConfigured()) {
            ArgumentCaptor<GeminiRequest> captor = ArgumentCaptor.forClass(GeminiRequest.class);
            verify(api).generateContent(anyString(), captor.capture());
            assertEquals(3, captor.getValue().contents.size());
        } else {
            assertEquals("GEMINI_NOT_CONFIGURED", res.getMessage());
        }
    }
}
