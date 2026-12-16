package com.example.expensetracker.core.network.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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

import okhttp3.MediaType;
import okhttp3.ResponseBody;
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

        GeminiRequest req = new GeminiRequest("System prompt", dirtyHistory, "Chắc mua ly trà sữa", true);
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
        assertEquals(512, req.generationConfig.maxOutputTokens);
        assertNotNull(req.generationConfig.thinkingConfig);
        assertEquals(0, req.generationConfig.thinkingConfig.thinkingBudget);

        GeminiRequest legacyReq = new GeminiRequest("System prompt", dirtyHistory, "Chắc mua ly trà sữa", false);
        assertNull(legacyReq.generationConfig.thinkingConfig);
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
    public void firstText_skipsThinkingPartsAndJoinsValidParts() {
        GeminiResponse response = new GeminiResponse();
        GeminiResponse.Candidate candidate = new GeminiResponse.Candidate();
        GeminiResponse.Content content = new GeminiResponse.Content();

        GeminiResponse.Part thoughtPart = new GeminiResponse.Part();
        thoughtPart.thought = Boolean.TRUE;
        thoughtPart.text = "Internal chain of thought";

        GeminiResponse.Part p1 = new GeminiResponse.Part();
        p1.text = "Ví còn ";
        GeminiResponse.Part p2 = new GeminiResponse.Part();
        p2.text = "500k nha bồ!";

        content.parts = Arrays.asList(thoughtPart, p1, p2);
        candidate.content = content;
        response.candidates = Arrays.asList(candidate);

        assertEquals("Ví còn 500k nha bồ!", response.firstText());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sendConversation_buildsMultiTurnRequestAndReturnsConfiguredErrorWhenEmptyKey() {
        GeminiApi api = mock(GeminiApi.class);
        GeminiChatRepositoryImpl emptyRepo = new GeminiChatRepositoryImpl(api, "", GeminiChatRepositoryImpl.DEFAULT_MODELS);
        assertFalse(emptyRepo.isConfigured());
        Result<String> res = emptyRepo.sendConversation("System", null, "Xin chào");
        assertFalse(res.isSuccess());
        assertEquals("GEMINI_NOT_CONFIGURED", res.getMessage());
        verify(api, never()).generateContent(anyString(), anyString(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sendConversation_fallsBackToSecondaryModelOn404And429() throws Exception {
        GeminiApi api = mock(GeminiApi.class);
        Call<GeminiResponse> call429 = mock(Call.class);
        Call<GeminiResponse> callOk = mock(Call.class);

        ResponseBody errBody = ResponseBody.create(MediaType.parse("application/json"), "{\"error\":\"quota\"}");
        when(call429.execute()).thenReturn(Response.error(429, errBody));

        GeminiResponse okResp = new GeminiResponse();
        GeminiResponse.Candidate cand = new GeminiResponse.Candidate();
        GeminiResponse.Content content = new GeminiResponse.Content();
        GeminiResponse.Part part = new GeminiResponse.Part();
        part.text = "Nay còn 50k nha bồ!";
        content.parts = Arrays.asList(part);
        cand.content = content;
        okResp.candidates = Arrays.asList(cand);
        when(callOk.execute()).thenReturn(Response.success(okResp));

        when(api.generateContent(eq("gemini-2.5-flash"), eq("test-key"), any(GeminiRequest.class))).thenReturn(call429);
        when(api.generateContent(eq("gemini-2.5-flash-lite"), eq("test-key"), any(GeminiRequest.class))).thenReturn(callOk);

        GeminiChatRepositoryImpl repo = new GeminiChatRepositoryImpl(
                api,
                "test-key",
                Arrays.asList("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
        );

        Result<String> res = repo.sendConversation(
                "Bạn thân tinh tế",
                Arrays.asList(new ChatTurn(ChatTurn.ROLE_USER, "Hi", 1L), new ChatTurn(ChatTurn.ROLE_MODEL, "Chào", 2L)),
                "Tui tiêu thêm 10k nha"
        );

        assertTrue(res.isSuccess());
        assertEquals("Nay còn 50k nha bồ!", res.getData());

        ArgumentCaptor<GeminiRequest> req25Captor = ArgumentCaptor.forClass(GeminiRequest.class);
        verify(api).generateContent(eq("gemini-2.5-flash"), eq("test-key"), req25Captor.capture());
        assertNotNull(req25Captor.getValue().generationConfig.thinkingConfig);
        verify(api, never()).generateContent(eq("gemini-2.0-flash"), anyString(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void defaultModelChainStartsWithFlashLiteLatestAndFallsBackOn503() throws Exception {
        assertEquals("gemini-flash-lite-latest", GeminiChatRepositoryImpl.DEFAULT_MODELS.get(0));

        GeminiApi api = mock(GeminiApi.class);
        Call<GeminiResponse> call503 = mock(Call.class);
        Call<GeminiResponse> callOk = mock(Call.class);

        ResponseBody errBody = ResponseBody.create(MediaType.parse("application/json"), "{\"error\":\"overloaded\"}");
        when(call503.execute()).thenReturn(Response.error(503, errBody));

        GeminiResponse okResp = new GeminiResponse();
        GeminiResponse.Candidate cand = new GeminiResponse.Candidate();
        GeminiResponse.Content content = new GeminiResponse.Content();
        GeminiResponse.Part part = new GeminiResponse.Part();
        part.text = "60k hơi xót ví nha bồ ơi!";
        content.parts = Arrays.asList(part);
        cand.content = content;
        okResp.candidates = Arrays.asList(cand);
        when(callOk.execute()).thenReturn(Response.success(okResp));

        when(api.generateContent(eq("gemini-flash-lite-latest"), eq("test-key"), any(GeminiRequest.class))).thenReturn(call503);
        when(api.generateContent(eq("gemini-3.5-flash-lite"), eq("test-key"), any(GeminiRequest.class))).thenReturn(callOk);

        GeminiChatRepositoryImpl repo = new GeminiChatRepositoryImpl(
                api, "test-key", GeminiChatRepositoryImpl.DEFAULT_MODELS
        );
        Result<String> res = repo.sendConversation("Sys", null, "Mỳ đặt shoppee food giá 60k thì sao");
        assertTrue(res.isSuccess());
        assertEquals("60k hơi xót ví nha bồ ơi!", res.getData());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sendConversation_preserves503OverTrailing404WhenAllModelsFail() throws Exception {
        GeminiApi api = mock(GeminiApi.class);
        Call<GeminiResponse> call503 = mock(Call.class);
        Call<GeminiResponse> call404 = mock(Call.class);
        when(call503.execute()).thenReturn(Response.error(503, ResponseBody.create(MediaType.parse("application/json"), "{}")));
        when(call404.execute()).thenReturn(Response.error(404, ResponseBody.create(MediaType.parse("application/json"), "{}")));

        when(api.generateContent(eq("gemini-flash-lite-latest"), eq("k"), any())).thenReturn(call503);
        when(api.generateContent(eq("gemini-3.5-flash-lite"), eq("k"), any())).thenReturn(call404);

        GeminiChatRepositoryImpl repo = new GeminiChatRepositoryImpl(
                api, "k", Arrays.asList("gemini-flash-lite-latest", "gemini-3.5-flash-lite")
        );
        Result<String> res = repo.sendConversation("Sys", null, "Alo");
        assertFalse(res.isSuccess());
        assertEquals("HTTP_503", res.getMessage());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sendConversation_stopsImmediatelyOnUnauthorized403() throws Exception {
        GeminiApi api = mock(GeminiApi.class);
        Call<GeminiResponse> call403 = mock(Call.class);
        ResponseBody errBody = ResponseBody.create(MediaType.parse("application/json"), "{\"error\":\"forbidden\"}");
        when(call403.execute()).thenReturn(Response.error(403, errBody));
        when(api.generateContent(eq("gemini-2.5-flash"), eq("bad-key"), any(GeminiRequest.class))).thenReturn(call403);

        GeminiChatRepositoryImpl repo = new GeminiChatRepositoryImpl(
                api,
                "bad-key",
                Arrays.asList("gemini-2.5-flash", "gemini-2.5-flash-lite")
        );

        Result<String> res = repo.sendConversation("Sys", null, "Alo");
        assertFalse(res.isSuccess());
        assertEquals("HTTP_403", res.getMessage());
        verify(api, never()).generateContent(eq("gemini-2.5-flash-lite"), anyString(), any());
    }
}
