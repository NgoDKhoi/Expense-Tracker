package com.example.expensetracker.viewmodel;

import android.content.SharedPreferences;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.MutableLiveData;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AiQueryResponse;
import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.model.FinancialIntent;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.example.expensetracker.core.domain.model.IntentPrediction;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.core.domain.repository.IAnomalyDetector;
import com.example.expensetracker.core.domain.repository.IAuthRepository;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;
import com.example.expensetracker.core.domain.repository.IIntentClassifier;
import com.example.expensetracker.core.domain.repository.ILeaderboardRepository;
import com.example.expensetracker.core.domain.usecase.AnalyzeFinancialQueryUseCase;
import com.example.expensetracker.core.domain.usecase.DetectSpendingAnomaliesUseCase;
import com.example.expensetracker.core.domain.usecase.ForecastMonthlySpendingUseCase;
import com.example.expensetracker.core.domain.usecase.GetAllLoansUseCase;
import com.example.expensetracker.core.domain.usecase.GetAllTransactionsUseCase;
import com.example.expensetracker.core.domain.usecase.GetAllWalletsUseCase;
import com.example.expensetracker.core.domain.usecase.GetCategoriesUseCase;
import com.example.expensetracker.core.domain.usecase.GetFriendsUseCase;
import com.example.expensetracker.core.domain.usecase.PiggyPersonaFormatter;
import com.example.expensetracker.core.domain.usecase.RemoveFriendUseCase;
import com.example.expensetracker.core.domain.usecase.RespondFriendRequestUseCase;
import com.example.expensetracker.core.domain.usecase.SearchFriendUseCase;
import com.example.expensetracker.core.domain.usecase.SendAiChatPromptUseCase;
import com.example.expensetracker.core.domain.usecase.SendFriendRequestUseCase;
import com.example.expensetracker.util.ChatHistoryStore;
import com.example.expensetracker.util.CurrencyFormatter;
import com.example.expensetracker.viewmodel.GamificationViewModel.ChatMessage;
import com.example.expensetracker.viewmodel.GamificationViewModel.EvolutionStage;
import com.example.expensetracker.viewmodel.GamificationViewModel.FriendActionEvent;
import com.example.expensetracker.viewmodel.GamificationViewModel.InsightsUiState;
import com.example.expensetracker.viewmodel.GamificationViewModel.LeaderboardEntry;
import com.example.expensetracker.viewmodel.GamificationViewModel.Mood;
import com.example.expensetracker.viewmodel.GamificationViewModel.PiggyUiState;
import com.example.expensetracker.viewmodel.GamificationViewModel.RankingMetric;
import com.example.expensetracker.viewmodel.GamificationViewModel.RankingScope;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class GamificationViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private GetAllTransactionsUseCase getAllTransactionsUseCase;
    private IAuthRepository authRepository;
    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;
    private SendAiChatPromptUseCase sendAiChatPromptUseCase;
    private ILeaderboardRepository leaderboardRepository;
    private IFriendshipRepository friendshipRepository;
    private IIntentClassifier intentClassifier;
    private IAnomalyDetector anomalyDetector;
    private MutableLiveData<List<TransactionModel>> transactionsLiveData;
    private long fixedNowMillis;
    private GamificationViewModel viewModel;

    @Before
    public void setUp() {
        getAllTransactionsUseCase = mock(GetAllTransactionsUseCase.class);
        authRepository = mock(IAuthRepository.class);
        prefs = mock(SharedPreferences.class);
        editor = mock(SharedPreferences.Editor.class);
        sendAiChatPromptUseCase = mock(SendAiChatPromptUseCase.class);
        leaderboardRepository = mock(ILeaderboardRepository.class);
        friendshipRepository = mock(IFriendshipRepository.class);
        when(friendshipRepository.getMyFriendships()).thenReturn(Result.success(Collections.emptyList()));

        transactionsLiveData = new MutableLiveData<>();
        when(getAllTransactionsUseCase.execute()).thenReturn(transactionsLiveData);
        when(prefs.contains(anyString())).thenReturn(false);
        when(prefs.edit()).thenReturn(editor);
        when(editor.putLong(anyString(), anyLong())).thenReturn(editor);
        when(editor.putString(anyString(), anyString())).thenReturn(editor);
        when(editor.putStringSet(anyString(), anySet())).thenReturn(editor);
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(false);

        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.NOVEMBER, 13, 12, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        fixedNowMillis = cal.getTimeInMillis();

        intentClassifier = mock(IIntentClassifier.class);
        when(intentClassifier.getConfidenceThreshold()).thenReturn(0.65f);
        when(intentClassifier.classify(anyString())).thenReturn(Result.success(
                new IntentPrediction(FinancialIntent.OUT_OF_SCOPE, 0.90f, 3L, new float[9])
        ));

        anomalyDetector = mock(IAnomalyDetector.class);
        when(anomalyDetector.getColdStartMinTransactions()).thenReturn(5);
        when(anomalyDetector.getPriorCategoryMean(anyString())).thenReturn(50_000.0);

        viewModel = buildMlViewModel(intentClassifier, anomalyDetector);
    }

    @Test
    public void computeMood_returnsCorrectMoodForCustomAndDefaultThresholds() {
        assertEquals(Mood.HAPPY, GamificationViewModel.computeMood(0.0));
        assertEquals(Mood.HAPPY, GamificationViewModel.computeMood(80_000.0));
        assertEquals(Mood.WORRIED, GamificationViewModel.computeMood(80_001.0));
        assertEquals(Mood.WORRIED, GamificationViewModel.computeMood(100_000.0));
        assertEquals(Mood.SAD, GamificationViewModel.computeMood(100_001.0));

        assertEquals(Mood.HAPPY, GamificationViewModel.computeMood(160_000.0, 200_000.0));
        assertEquals(Mood.WORRIED, GamificationViewModel.computeMood(170_000.0, 200_000.0));
        assertEquals(Mood.SAD, GamificationViewModel.computeMood(205_000.0, 200_000.0));
    }

    @Test
    public void computeStage_returnsCorrectEvolutionStageForStreaks() {
        assertEquals(EvolutionStage.BABY, GamificationViewModel.computeStage(0));
        assertEquals(EvolutionStage.BABY, GamificationViewModel.computeStage(6));
        assertEquals(EvolutionStage.STUDENT, GamificationViewModel.computeStage(7));
        assertEquals(EvolutionStage.STUDENT, GamificationViewModel.computeStage(20));
        assertEquals(EvolutionStage.ADULT, GamificationViewModel.computeStage(21));
        assertEquals(EvolutionStage.ADULT, GamificationViewModel.computeStage(49));
        assertEquals(EvolutionStage.ROYAL, GamificationViewModel.computeStage(50));
        assertEquals(EvolutionStage.ROYAL, GamificationViewModel.computeStage(100));
    }

    @Test
    public void onPiggyTapped_rotatesSpeechBubbleText() {
        PiggyUiState initial = viewModel.getPiggyState().getValue();
        assertNotNull(initial);
        String firstSpeech = initial.speechBubbleText;

        viewModel.onPiggyTapped();
        PiggyUiState afterTap = viewModel.getPiggyState().getValue();
        assertNotNull(afterTap);
        assertNotEquals(firstSpeech, afterTap.speechBubbleText);
    }

    @Test
    public void transactionsUpdate_computesDailySpentStreakAndTotalSafeDays() {
        TransactionModel tMinus4 = expense(daysAgo(4), 50_000.0, "Food");
        TransactionModel tMinus3 = expense(daysAgo(3), 150_000.0, "Shopping");
        TransactionModel tMinus2 = expense(daysAgo(2), 30_000.0, "Food");
        TransactionModel tToday = expense(daysAgo(0), 90_000.0, "Transport");

        TransactionModel incomeToday = new TransactionModel.Builder()
                .amount(500_000.0)
                .type("INCOME")
                .timestamp(daysAgo(0))
                .build();
        TransactionModel deletedToday = expense(daysAgo(0), 200_000.0, "Food");
        deletedToday.setDeleted(true);

        transactionsLiveData.setValue(Arrays.asList(tMinus4, tMinus3, tMinus2, tToday, incomeToday, deletedToday));
        // Day -1 had no transaction, so checking in Day -1 keeps the streak alive
        viewModel.recordDailyCheckIn(daysAgo(1).getTime());

        PiggyUiState state = viewModel.getPiggyState().getValue();
        assertNotNull(state);
        assertEquals(90_000.0, state.dailySpent, 0.01);
        assertEquals(Mood.WORRIED, state.mood);
        assertEquals(3, state.streakDays);
        assertEquals(4, state.totalSafeDays);
    }

    @Test
    public void inactiveDayWithoutCheckInOrTransaction_breaksStreakButKeepsTotalSafeDays() {
        TransactionModel tMinus2 = expense(daysAgo(2), 30_000.0, "Food");
        TransactionModel tToday = expense(daysAgo(0), 40_000.0, "Food");

        transactionsLiveData.setValue(Arrays.asList(tMinus2, tToday));

        PiggyUiState state = viewModel.getPiggyState().getValue();
        assertNotNull(state);
        assertEquals(1, state.streakDays);
        assertEquals(2, state.totalSafeDays);
    }

    @Test
    public void suggestDailyBudget_computesRecommendedCapFromThreeStepInputs() {
        double suggested = GamificationViewModel.suggestDailyBudget(15_000_000.0, 6_000_000.0, 20);
        assertEquals(200_000.0, suggested, 0.01);
    }

    @Test
    public void guestMode_hasEmptyLeaderboardWithoutMockUsers_butKeepsLocalPiggyStats() {
        transactionsLiveData.setValue(Collections.singletonList(expense(daysAgo(0), 30_000.0, "Food")));
        viewModel.refreshUserIdentity();
        viewModel.syncLeaderboardWithCloud();

        assertEquals(Boolean.FALSE, viewModel.getIsSignedIn().getValue());
        List<LeaderboardEntry> guestEntries = viewModel.getLeaderboardEntries().getValue();
        assertNotNull(guestEntries);
        assertTrue(guestEntries.isEmpty());

        PiggyUiState piggy = viewModel.getPiggyState().getValue();
        assertNotNull(piggy);
        assertEquals(1, piggy.streakDays);
        assertEquals(1, piggy.totalSafeDays);
    }

    @Test
    public void syncLeaderboardWithCloud_splitsGlobalAcceptedFriendsIncomingAndOutgoing() {
        UserModel signedIn = new UserModel("u1", "khoi@example.com", "Khôi", "khoing");
        when(authRepository.getCurrentUser()).thenReturn(signedIn);
        viewModel.refreshUserIdentity();
        transactionsLiveData.setValue(Collections.singletonList(expense(daysAgo(0), 20_000.0, "Food")));

        when(leaderboardRepository.fetchTopProfiles(anyInt())).thenReturn(Result.success(Arrays.asList(
                new LeaderboardProfileModel("u2", "Lan Anh", "@lananh", 42, 60, "ADULT"),
                new LeaderboardProfileModel("u3", "Quang", "@quang", 15, 80, "STUDENT")
        )));
        when(friendshipRepository.getMyFriendships()).thenReturn(Result.success(Arrays.asList(
                new FriendshipModel("f1", "u2", "Lan Anh", "@lananh", 42, 60, "ADULT", FriendshipStatus.ACCEPTED, "t1"),
                new FriendshipModel("f2", "u3", "Quang", "@quang", 15, 80, "STUDENT", FriendshipStatus.PENDING_INCOMING, "t2"),
                new FriendshipModel("f3", "u4", "Vy", "@vy_ng", 5, 9, "BABY", FriendshipStatus.PENDING_OUTGOING, "t3")
        )));

        viewModel.syncLeaderboardWithCloud();

        assertEquals(1, viewModel.getIncomingRequests().getValue().size());
        assertEquals("f2", viewModel.getIncomingRequests().getValue().get(0).getFriendshipId());
        assertEquals(1, viewModel.getOutgoingRequests().getValue().size());
        assertEquals("f3", viewModel.getOutgoingRequests().getValue().get(0).getFriendshipId());

        // Global sorted by Streak desc -> Lan Anh (42), Quang (15), Khoi (1)
        List<LeaderboardEntry> global = viewModel.getLeaderboardEntries().getValue();
        assertNotNull(global);
        assertEquals(3, global.size());
        assertEquals("u2", global.get(0).userId);
        assertEquals(FriendshipStatus.ACCEPTED, global.get(0).friendshipStatus);

        // Sort by Total Safe Days -> Quang (80) rises to #1
        viewModel.setRankingMetric(RankingMetric.TOTAL_SAFE_DAYS);
        List<LeaderboardEntry> bySafeDays = viewModel.getLeaderboardEntries().getValue();
        assertEquals("u3", bySafeDays.get(0).userId);

        // Friends scope -> only ACCEPTED friend + current user
        viewModel.setRankingScope(RankingScope.FRIENDS);
        List<LeaderboardEntry> friends = viewModel.getLeaderboardEntries().getValue();
        assertNotNull(friends);
        assertEquals(2, friends.size());
        for (LeaderboardEntry e : friends) {
            assertTrue(e.isCurrentUser || e.isFriend);
        }

        // Signing out wipes remote leaderboard immediately
        when(authRepository.getCurrentUser()).thenReturn(null);
        viewModel.refreshUserIdentity();
        assertEquals(Boolean.FALSE, viewModel.getIsSignedIn().getValue());
        assertTrue(viewModel.getLeaderboardEntries().getValue().isEmpty());
        assertTrue(viewModel.getIncomingRequests().getValue().isEmpty());
    }

    @Test
    public void friendActions_callUseCasesAndEmitEvents() {
        UserModel signedIn = new UserModel("u1", "khoi@example.com", "Khôi", "khoing");
        when(authRepository.getCurrentUser()).thenReturn(signedIn);
        viewModel.refreshUserIdentity();

        LeaderboardProfileModel target = new LeaderboardProfileModel("u2", "Lan Anh", "@lananh", 42, 60, "ADULT");
        when(friendshipRepository.searchUserByUsername("lananh")).thenReturn(Result.success(target));
        when(friendshipRepository.sendFriendRequest("u2")).thenReturn(Result.success(
                new FriendshipModel("f1", "u2", "Lan Anh", "@lananh", 42, 60, "ADULT", FriendshipStatus.PENDING_OUTGOING, "now")
        ));
        when(friendshipRepository.acceptFriendRequest("f2")).thenReturn(Result.success(null));
        when(friendshipRepository.removeOrDeclineFriendship("f1")).thenReturn(Result.success(null));
        when(leaderboardRepository.fetchTopProfiles(anyInt())).thenReturn(Result.success(Collections.emptyList()));

        viewModel.searchFriendByUsername("@lananh");
        assertTrue(viewModel.getFriendSearchResult().getValue().isSuccess());

        viewModel.sendFriendRequest("u2", "Lan Anh");
        assertEquals(FriendActionEvent.Type.REQUEST_SENT, viewModel.getFriendActionEvent().getValue().type);

        viewModel.respondFriendRequest("f2", true, "Quang");
        assertEquals(FriendActionEvent.Type.REQUEST_ACCEPTED, viewModel.getFriendActionEvent().getValue().type);

        viewModel.cancelOrRemoveFriend("f1", false, "Lan Anh");
        assertEquals(FriendActionEvent.Type.UNFRIENDED, viewModel.getFriendActionEvent().getValue().type);
    }

    @Test
    public void setDailyBudgetLimit_persistsLimitAndRecalculatesMoodAndStreak() {
        TransactionModel tMinus1 = expense(daysAgo(1), 150_000.0, "Food");
        TransactionModel tToday = expense(daysAgo(0), 120_000.0, "Food");
        transactionsLiveData.setValue(Arrays.asList(tMinus1, tToday));

        PiggyUiState before = viewModel.getPiggyState().getValue();
        assertNotNull(before);
        assertEquals(Mood.SAD, before.mood);
        assertEquals(0, before.streakDays);

        clearInvocations(editor);
        viewModel.setDailyBudgetLimit(200_000.0);

        verify(editor).putLong(
                eq(GamificationViewModel.KEY_DAILY_BUDGET_LIMIT),
                eq(Double.doubleToRawLongBits(200_000.0))
        );
        verify(editor).apply();

        PiggyUiState after = viewModel.getPiggyState().getValue();
        assertNotNull(after);
        assertEquals(200_000.0, after.dailyLimit, 0.01);
        assertEquals(Mood.HAPPY, after.mood);
        assertEquals(2, after.streakDays);
        assertEquals(2, after.totalSafeDays);
    }

    @Test
    public void refreshUserIdentity_updatesLeaderboardEntryForSignedInUserAndClearsGuest() {
        assertTrue(viewModel.getLeaderboardEntries().getValue().isEmpty());

        when(authRepository.getCurrentUser()).thenReturn(new UserModel("u1", "khoi@example.com", "Khôi Nguyễn", "khoing"));
        when(leaderboardRepository.fetchTopProfiles(anyInt())).thenReturn(Result.success(Collections.emptyList()));
        viewModel.refreshUserIdentity();
        viewModel.syncLeaderboardWithCloud();

        LeaderboardEntry signedInEntry = findCurrentUserEntry(viewModel.getLeaderboardEntries().getValue());
        assertNotNull(signedInEntry);
        assertEquals("Khôi Nguyễn", signedInEntry.displayName);
        assertEquals("@khoing", signedInEntry.username);
    }

    @Test
    public void setRankingMetricAndScope_showsFriendsEmptyWhenNoAcceptedFriends() {
        when(authRepository.getCurrentUser()).thenReturn(new UserModel("u1", "khoi@example.com", "Khôi", "khoing"));
        viewModel.refreshUserIdentity();
        when(leaderboardRepository.fetchTopProfiles(anyInt())).thenReturn(Result.success(Arrays.asList(
                new LeaderboardProfileModel("u2", "Minh Anh", "@minhanh", 56, 78, "ROYAL"),
                new LeaderboardProfileModel("u3", "Bảo", "@quocbao", 19, 85, "STUDENT")
        )));
        viewModel.syncLeaderboardWithCloud();

        viewModel.setRankingMetric(RankingMetric.STREAK);
        List<LeaderboardEntry> streakList = viewModel.getLeaderboardEntries().getValue();
        assertNotNull(streakList);
        assertEquals(3, streakList.size());
        assertEquals("u2", streakList.get(0).userId);

        viewModel.setRankingMetric(RankingMetric.TOTAL_SAFE_DAYS);
        List<LeaderboardEntry> totalDaysList = viewModel.getLeaderboardEntries().getValue();
        assertNotNull(totalDaysList);
        assertEquals("u3", totalDaysList.get(0).userId);

        viewModel.setRankingScope(RankingScope.FRIENDS);
        List<LeaderboardEntry> friendsList = viewModel.getLeaderboardEntries().getValue();
        assertNotNull(friendsList);
        assertTrue(friendsList.isEmpty());
    }

    @Test
    public void initialState_seedsGreetingChatMessage() {
        List<ChatMessage> messages = viewModel.getChatMessages().getValue();
        assertNotNull(messages);
        assertEquals(1, messages.size());
        assertFalse(messages.get(0).isUser);
    }

    @Test
    public void sendChatMessage_usesGeminiReplyWhenConfiguredAndSuccessful() {
        String openQuery = "Cuối tuần này ăn gì vừa ngon vừa tiết kiệm?";
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);
        when(sendAiChatPromptUseCase.execute(anyString(), eq(openQuery)))
                .thenReturn(Result.success("Làm tô bún thịt nướng vừa ngon vừa hợp ví bồ ơi!"));
        when(sendAiChatPromptUseCase.executeConversation(anyString(), anyList(), eq(openQuery)))
                .thenReturn(Result.success("Làm tô bún thịt nướng vừa ngon vừa hợp ví bồ ơi!"));

        viewModel.sendChatMessage(openQuery);

        List<ChatMessage> messages = viewModel.getChatMessages().getValue();
        assertNotNull(messages);
        assertEquals(3, messages.size());
        assertTrue(messages.get(1).isUser);
        assertEquals(openQuery, messages.get(1).text);
        assertFalse(messages.get(2).isUser);
        assertEquals("Làm tô bún thịt nướng vừa ngon vừa hợp ví bồ ơi!", messages.get(2).text);
        assertEquals(Boolean.FALSE, viewModel.getIsAiTyping().getValue());
    }

    @Test
    public void sendChatMessage_usesLocalTfliteForStructuredQueriesEvenWhenGeminiFails() {
        transactionsLiveData.setValue(Arrays.asList(
                expense(daysAgo(0), 65_000.0, "Food"),
                expense(daysAgo(1), 180_000.0, "Shopping")
        ));
        when(intentClassifier.classify("🔥 Danh mục tốn nhất"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.QUERY_TOP_CATEGORY, 0.94f, 6L, new float[9]
                )));
        when(intentClassifier.classify("📊 Phân tích hôm nay"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.QUERY_TODAY_SUMMARY, 0.96f, 5L, new float[9]
                )));
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(false);

        viewModel.sendChatMessage("🔥 Danh mục tốn nhất");

        List<ChatMessage> messages = viewModel.getChatMessages().getValue();
        assertNotNull(messages);
        assertEquals(3, messages.size());
        String reply = messages.get(2).text;
        assertTrue(reply.contains("Shopping"));
        assertTrue(reply.contains("180,000 ₫"));

        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);
        when(sendAiChatPromptUseCase.executeConversation(anyString(), anyList(), eq("📊 Phân tích hôm nay")))
                .thenReturn(Result.error("HTTP_500", null));

        viewModel.sendChatMessage("📊 Phân tích hôm nay");
        messages = viewModel.getChatMessages().getValue();
        assertNotNull(messages);
        assertEquals(5, messages.size());
        assertTrue(messages.get(4).text.contains("65,000 ₫"));
    }

    @Test
    public void piggyTone_persistsAndUpdatesSpeechBubbleWithPersonaFormatter() {
        IIntentClassifier classifier = mock(IIntentClassifier.class);
        IAnomalyDetector detector = mock(IAnomalyDetector.class);
        when(detector.getColdStartMinTransactions()).thenReturn(5);
        when(detector.getPriorCategoryMean(anyString())).thenReturn(50_000.0);

        GamificationViewModel mlVm = buildMlViewModel(classifier, detector);
        assertEquals(PiggyTone.GENZ_PLAYFUL, mlVm.getPiggyTone().getValue());

        clearInvocations(editor);
        mlVm.setPiggyTone(PiggyTone.SAVAGE_ROAST);

        assertEquals(PiggyTone.SAVAGE_ROAST, mlVm.getPiggyTone().getValue());
        verify(editor).putString(GamificationViewModel.KEY_PIGGY_TONE, PiggyTone.SAVAGE_ROAST.name());
        PiggyUiState state = mlVm.getPiggyState().getValue();
        assertNotNull(state);
        assertTrue(state.speechBubbleText.contains("đại gia") || state.speechBubbleText.contains("Heo tui"));
    }

    @Test
    public void sendChatMessage_unifiedHybridRoutesMetricsLocallyHidesBadgeAndIncludesLoansInCloudPrompt() {
        IIntentClassifier classifier = mock(IIntentClassifier.class);
        when(classifier.getConfidenceThreshold()).thenReturn(0.65f);
        when(classifier.classify("Hôm nay tiêu bao nhiêu rồi?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.QUERY_TODAY_SUMMARY, 0.96f, 14L, new float[9]
                )));
        when(classifier.classify("Ai đang nợ tui chưa trả?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.OUT_OF_SCOPE, 0.90f, 9L, new float[9]
                )));
        when(classifier.classify("Cuối tuần này nên cân đối tiền bạc thế nào?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.OUT_OF_SCOPE, 0.90f, 9L, new float[9]
                )));

        IAnomalyDetector detector = mock(IAnomalyDetector.class);
        when(detector.getColdStartMinTransactions()).thenReturn(5);
        when(detector.getPriorCategoryMean(anyString())).thenReturn(50_000.0);

        GetAllLoansUseCase loansUseCase = mock(GetAllLoansUseCase.class);
        MutableLiveData<List<LoanModel>> loansLd = new MutableLiveData<>();
        LoanModel openLend = new LoanModel();
        openLend.setUuid("loan-1");
        openLend.setCounterpartyName("Nguyễn Văn An");
        openLend.setAmount(250_000.0);
        openLend.setType(LoanType.LEND);
        openLend.setStatus(LoanStatus.OPEN);
        openLend.setCreatedAtMillis(fixedNowMillis - 5 * 86_400_000L);
        openLend.setDueDateMillis(fixedNowMillis + 2 * 86_400_000L);
        openLend.setNote("Tiền cà phê");
        loansLd.setValue(Collections.singletonList(openLend));
        when(loansUseCase.execute()).thenReturn(loansLd);

        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);
        when(sendAiChatPromptUseCase.executeConversation(anyString(), anyList(), eq("Cuối tuần này nên cân đối tiền bạc thế nào?")))
                .thenReturn(Result.success("Nguyễn Văn An đang nợ bạn 250,000đ nha!"));

        GamificationViewModel mlVm = buildMlViewModel(classifier, detector, loansUseCase);

        // 1) Local NLU statistical query & Loans fast-path run locally (<1ms) with NO Gemini call and NO sourceBadge
        mlVm.sendChatMessage("Hôm nay tiêu bao nhiêu rồi?");
        List<ChatMessage> msgs = mlVm.getChatMessages().getValue();
        assertNotNull(msgs);
        ChatMessage localReply = msgs.get(msgs.size() - 1);
        assertNull(localReply.sourceBadge);
        verify(sendAiChatPromptUseCase, never()).executeConversation(anyString(), anyList(), eq("Hôm nay tiêu bao nhiêu rồi?"));

        mlVm.sendChatMessage("Ai đang nợ tui chưa trả?");
        msgs = mlVm.getChatMessages().getValue();
        assertNotNull(msgs);
        ChatMessage localLoansReply = msgs.get(msgs.size() - 1);
        assertTrue(localLoansReply.text.contains("Nguyễn Văn An"));
        assertTrue(localLoansReply.text.contains("250,000"));
        assertNull(localLoansReply.sourceBadge);
        verify(sendAiChatPromptUseCase, never()).executeConversation(anyString(), anyList(), eq("Ai đang nợ tui chưa trả?"));

        // 2) Open advice query routes to Gemini Cloud with Loans summary in system prompt and NO sourceBadge
        mlVm.sendChatMessage("Cuối tuần này nên cân đối tiền bạc thế nào?");
        msgs = mlVm.getChatMessages().getValue();
        assertNotNull(msgs);
        ChatMessage cloudReply = msgs.get(msgs.size() - 1);
        assertEquals("Nguyễn Văn An đang nợ bạn 250,000đ nha!", cloudReply.text);
        assertNull(cloudReply.sourceBadge);

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(sendAiChatPromptUseCase).executeConversation(promptCaptor.capture(), anyList(), eq("Cuối tuần này nên cân đối tiền bạc thế nào?"));
        assertTrue(promptCaptor.getValue().contains("Nguyễn Văn An"));
        assertTrue(promptCaptor.getValue().contains("250,000"));
    }

    @Test
    public void insightsState_tracksColdStartVsPersonalizedAndSurfacesAnomalies() {
        IIntentClassifier classifier = mock(IIntentClassifier.class);
        IAnomalyDetector detector = mock(IAnomalyDetector.class);
        when(detector.getColdStartMinTransactions()).thenReturn(5);
        when(detector.getPriorCategoryMean(anyString())).thenReturn(50_000.0);
        when(detector.evaluate(any(TransactionModel.class), anyDouble(), anyDouble(), anyInt(), anyBoolean()))
                .thenAnswer(inv -> {
                    TransactionModel tx = inv.getArgument(0);
                    boolean coldStart = inv.getArgument(4);
                    boolean isAnomaly = tx.getAmount() >= 500_000.0;
                    return Result.success(new AnomalyReport(
                            tx,
                            isAnomaly ? 88 : 12,
                            isAnomaly ? 0.95 : 0.05,
                            0.40,
                            isAnomaly,
                            isAnomaly ? AnomalyReason.OVER_DAILY_LIMIT : AnomalyReason.NORMAL,
                            coldStart,
                            4L
                    ));
                });

        GamificationViewModel mlVm = buildMlViewModel(classifier, detector);

        // < 5 expenses -> cold start baseline
        transactionsLiveData.setValue(Arrays.asList(
                expense(daysAgo(1), 40_000.0, "Food"),
                expense(daysAgo(0), 50_000.0, "Drink")
        ));
        InsightsUiState coldState = mlVm.getInsightsState().getValue();
        assertNotNull(coldState);
        assertNotNull(coldState.forecast);
        assertTrue(coldState.coldStartBaseline);
        assertTrue(coldState.anomalies.isEmpty());
        assertFalse(coldState.forecastComment.isEmpty());

        // >= 5 expenses with 1 anomaly -> personalized baseline + anomaly surfaced
        transactionsLiveData.setValue(Arrays.asList(
                expense(daysAgo(4), 40_000.0, "Food"),
                expense(daysAgo(3), 45_000.0, "Drink"),
                expense(daysAgo(2), 50_000.0, "Food"),
                expense(daysAgo(1), 40_000.0, "Transport"),
                expense(daysAgo(0), 650_000.0, "Shopping")
        ));
        InsightsUiState personalState = mlVm.getInsightsState().getValue();
        assertNotNull(personalState);
        assertFalse(personalState.coldStartBaseline);
        assertEquals(1, personalState.anomalies.size());
        assertEquals(88, personalState.anomalies.get(0).getAnomalyScore());
        assertFalse(personalState.anomalyComment.isEmpty());
    }

    @Test
    public void chatHistory_persistsRestoresClearAndSyncsCurrency() {
        Map<String, String> backing = new HashMap<>();
        backing.put(CurrencyFormatter.KEY_CURRENCY_SYMBOL, "$");

        SharedPreferences memPrefs = mock(SharedPreferences.class);
        SharedPreferences.Editor memEditor = mock(SharedPreferences.Editor.class);
        when(memPrefs.edit()).thenReturn(memEditor);
        when(memPrefs.getString(anyString(), any())).thenAnswer(inv -> {
            String k = inv.getArgument(0);
            String d = inv.getArgument(1);
            return backing.containsKey(k) ? backing.get(k) : d;
        });
        when(memEditor.putString(anyString(), anyString())).thenAnswer(inv -> {
            backing.put(inv.getArgument(0), inv.getArgument(1));
            return memEditor;
        });
        when(memEditor.putLong(anyString(), anyLong())).thenReturn(memEditor);
        when(memEditor.putStringSet(anyString(), anySet())).thenReturn(memEditor);
        when(memEditor.remove(anyString())).thenAnswer(inv -> {
            backing.remove(inv.getArgument(0));
            return memEditor;
        });

        IIntentClassifier classifier = mock(IIntentClassifier.class);
        when(classifier.getConfidenceThreshold()).thenReturn(0.65f);
        when(classifier.classify("Hôm nay tiêu bao nhiêu?"))
                .thenReturn(Result.success(new IntentPrediction(FinancialIntent.QUERY_TODAY_SUMMARY, 0.95f, 5L, new float[9])));

        IAnomalyDetector detector = mock(IAnomalyDetector.class);
        when(detector.getColdStartMinTransactions()).thenReturn(5);
        when(detector.getPriorCategoryMean(anyString())).thenReturn(50_000.0);

        GetAllWalletsUseCase walletsUseCase = mock(GetAllWalletsUseCase.class);
        GetCategoriesUseCase categoriesUseCase = mock(GetCategoriesUseCase.class);
        when(walletsUseCase.execute()).thenReturn(new MutableLiveData<>());
        when(categoriesUseCase.execute(anyString())).thenReturn(new MutableLiveData<>());

        PiggyPersonaFormatter formatter = new PiggyPersonaFormatter();
        DetectSpendingAnomaliesUseCase detectAnomalies = new DetectSpendingAnomaliesUseCase(detector);
        ForecastMonthlySpendingUseCase forecastUseCase = new ForecastMonthlySpendingUseCase();
        AnalyzeFinancialQueryUseCase analyzeUseCase = new AnalyzeFinancialQueryUseCase(
                classifier, detectAnomalies, forecastUseCase, sendAiChatPromptUseCase, formatter
        );
        ChatHistoryStore store = new ChatHistoryStore(memPrefs);

        GamificationViewModel vm1 = new GamificationViewModel(
                getAllTransactionsUseCase, authRepository, memPrefs,
                leaderboardRepository, walletsUseCase, categoriesUseCase, analyzeUseCase,
                detectAnomalies, forecastUseCase, formatter, store, Runnable::run, () -> fixedNowMillis
        );

        vm1.sendChatMessage("Hôm nay tiêu bao nhiêu?");
        List<ChatMessage> msgs = vm1.getChatMessages().getValue();
        assertNotNull(msgs);
        assertTrue(msgs.get(msgs.size() - 1).text.contains("$"));

        // New ViewModel instance restores conversation from ChatHistoryStore
        GamificationViewModel vm2 = new GamificationViewModel(
                getAllTransactionsUseCase, authRepository, memPrefs,
                leaderboardRepository, walletsUseCase, categoriesUseCase, analyzeUseCase,
                detectAnomalies, forecastUseCase, formatter, store, Runnable::run, () -> fixedNowMillis
        );
        List<ChatMessage> restored = vm2.getChatMessages().getValue();
        assertNotNull(restored);
        assertEquals(msgs.size(), restored.size());
        assertEquals("Hôm nay tiêu bao nhiêu?", restored.get(1).text);

        // Clearing wipes persisted history and seeds fresh time-aware USD greeting
        vm2.clearChatHistory();
        List<ChatMessage> afterClear = vm2.getChatMessages().getValue();
        assertNotNull(afterClear);
        assertEquals(1, afterClear.size());
        assertTrue(afterClear.get(0).text.contains("$"));
        assertTrue(store.load().isEmpty());
    }

    private GamificationViewModel buildMlViewModel(IIntentClassifier classifier, IAnomalyDetector detector) {
        GetAllLoansUseCase loansUseCase = mock(GetAllLoansUseCase.class);
        when(loansUseCase.execute()).thenReturn(new MutableLiveData<>(Collections.emptyList()));
        return buildMlViewModel(classifier, detector, loansUseCase);
    }

    private GamificationViewModel buildMlViewModel(IIntentClassifier classifier,
                                                   IAnomalyDetector detector,
                                                   GetAllLoansUseCase loansUseCase) {
        GetAllWalletsUseCase walletsUseCase = mock(GetAllWalletsUseCase.class);
        GetCategoriesUseCase categoriesUseCase = mock(GetCategoriesUseCase.class);
        MutableLiveData<List<WalletModel>> walletsLd = new MutableLiveData<>();
        MutableLiveData<List<CategoryModel>> catsLd = new MutableLiveData<>();
        when(walletsUseCase.execute()).thenReturn(walletsLd);
        when(categoriesUseCase.execute(anyString())).thenReturn(catsLd);

        PiggyPersonaFormatter formatter = new PiggyPersonaFormatter();
        DetectSpendingAnomaliesUseCase detectAnomalies = new DetectSpendingAnomaliesUseCase(detector);
        ForecastMonthlySpendingUseCase forecastUseCase = new ForecastMonthlySpendingUseCase();
        AnalyzeFinancialQueryUseCase analyzeUseCase = new AnalyzeFinancialQueryUseCase(
                classifier, detectAnomalies, forecastUseCase, sendAiChatPromptUseCase, formatter
        );

        return new GamificationViewModel(
                getAllTransactionsUseCase,
                authRepository,
                prefs,
                leaderboardRepository,
                walletsUseCase,
                categoriesUseCase,
                loansUseCase,
                analyzeUseCase,
                detectAnomalies,
                forecastUseCase,
                formatter,
                null,
                new SearchFriendUseCase(friendshipRepository, authRepository),
                new GetFriendsUseCase(friendshipRepository),
                new SendFriendRequestUseCase(friendshipRepository, authRepository),
                new RespondFriendRequestUseCase(friendshipRepository),
                new RemoveFriendUseCase(friendshipRepository),
                Runnable::run,
                () -> fixedNowMillis
        );
    }

    private Date daysAgo(int days) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(fixedNowMillis);
        cal.add(Calendar.DAY_OF_YEAR, -days);
        return cal.getTime();
    }

    private static TransactionModel expense(Date timestamp, double amount, String category) {
        return new TransactionModel.Builder()
                .amount(amount)
                .category(category)
                .type("EXPENSE")
                .timestamp(timestamp)
                .build();
    }

    private static LeaderboardEntry findCurrentUserEntry(List<LeaderboardEntry> list) {
        if (list == null) {
            return null;
        }
        for (LeaderboardEntry entry : list) {
            if (entry.isCurrentUser) {
                return entry;
            }
        }
        return null;
    }
}
