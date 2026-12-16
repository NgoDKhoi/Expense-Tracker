package com.example.expensetracker.viewmodel;

import android.content.SharedPreferences;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AiQueryResponse;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.model.SpendingForecast;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;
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
import com.example.expensetracker.core.domain.usecase.SendFriendRequestUseCase;
import com.example.expensetracker.util.ChatHistoryStore;
import com.example.expensetracker.util.CurrencyFormatter;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.function.LongSupplier;

import javax.inject.Inject;

/**
 * ViewModel driving the Virtual Piggy Pet state, Saving Leaderboard, and Gemini AI Piggy Assistant.
 */
public class GamificationViewModel extends ViewModel {

    public enum Mood {
        HAPPY,
        WORRIED,
        SAD
    }

    public enum EvolutionStage {
        BABY,
        STUDENT,
        ADULT,
        ROYAL
    }

    public enum RankingMetric {
        STREAK,
        TOTAL_SAFE_DAYS
    }

    public enum RankingScope {
        GLOBAL,
        FRIENDS
    }

    public static final double DEFAULT_DAILY_BUDGET_LIMIT = 100_000.0;
    public static final double HAPPY_RATIO = 0.80;
    public static final String KEY_DAILY_BUDGET_LIMIT = "gamification_daily_limit";
    public static final String KEY_ACTIVE_CHECKIN_DAYS = "gamification_active_days";
    public static final String KEY_PIGGY_TONE = "gamification_piggy_tone";
    public static final String GUEST_DISPLAY_NAME = "Bạn (Khách)";
    public static final String GUEST_HANDLE = "@guest";
    private static final int MAX_LOOKBACK_DAYS = 3650;
    private static final int COLD_START_MIN_TX = 5;

    public static final class PiggyUiState {
        public final double dailySpent;
        public final double dailyLimit;
        public final int streakDays;
        public final int totalSafeDays;
        public final Mood mood;
        public final EvolutionStage stage;
        public final String speechBubbleText;
        public final int budgetProgressPercent;

        public PiggyUiState(double dailySpent,
                            double dailyLimit,
                            int streakDays,
                            int totalSafeDays,
                            Mood mood,
                            EvolutionStage stage,
                            String speechBubbleText) {
            this.dailySpent = dailySpent;
            this.dailyLimit = dailyLimit;
            this.streakDays = streakDays;
            this.totalSafeDays = totalSafeDays;
            this.mood = mood;
            this.stage = stage;
            this.speechBubbleText = speechBubbleText;
            this.budgetProgressPercent = dailyLimit > 0
                    ? Math.min(100, (int) Math.round((dailySpent / dailyLimit) * 100))
                    : 0;
        }
    }

    public static final class LeaderboardEntry {
        public final int rank;
        public final String userId;
        public final String displayName;
        public final String username;
        public final int streakDays;
        public final int totalSafeDays;
        public final EvolutionStage stage;
        public final boolean isCurrentUser;
        public final boolean isFriend;
        public final String friendshipId;
        public final FriendshipStatus friendshipStatus;

        public LeaderboardEntry(int rank,
                                String userId,
                                String displayName,
                                String username,
                                int streakDays,
                                int totalSafeDays,
                                EvolutionStage stage,
                                boolean isCurrentUser,
                                String friendshipId,
                                FriendshipStatus friendshipStatus) {
            this.rank = rank;
            this.userId = userId;
            this.displayName = displayName;
            this.username = username;
            this.streakDays = streakDays;
            this.totalSafeDays = totalSafeDays;
            this.stage = stage;
            this.isCurrentUser = isCurrentUser;
            this.friendshipId = friendshipId;
            this.friendshipStatus = friendshipStatus;
            this.isFriend = friendshipStatus == FriendshipStatus.ACCEPTED;
        }
    }

    public static final class FriendActionEvent {
        public enum Type {
            REQUEST_SENT,
            REQUEST_ACCEPTED,
            REQUEST_DECLINED,
            REQUEST_CANCELLED,
            UNFRIENDED,
            ERROR
        }

        public final Type type;
        public final String targetLabel;
        public final String errorCode;

        private FriendActionEvent(Type type, String targetLabel, String errorCode) {
            this.type = type;
            this.targetLabel = targetLabel;
            this.errorCode = errorCode;
        }

        public static FriendActionEvent success(Type type, String targetLabel) {
            return new FriendActionEvent(type, targetLabel, null);
        }

        public static FriendActionEvent error(String errorCode) {
            return new FriendActionEvent(Type.ERROR, null, errorCode);
        }
    }

    public static final class ChatMessage {
        public final String text;
        public final boolean isUser;
        public final long timestamp;
        public final String sourceBadge;

        public ChatMessage(String text, boolean isUser, long timestamp) {
            this(text, isUser, timestamp, null);
        }

        public ChatMessage(String text, boolean isUser, long timestamp, String sourceBadge) {
            this.text = text;
            this.isUser = isUser;
            this.timestamp = timestamp;
            this.sourceBadge = sourceBadge;
        }
    }

    public static final class InsightsUiState {
        public final SpendingForecast forecast;
        public final List<AnomalyReport> anomalies;
        public final boolean coldStartBaseline;
        public final String forecastComment;
        public final String anomalyComment;
        public final PiggyTone tone;

        public InsightsUiState(SpendingForecast forecast,
                               List<AnomalyReport> anomalies,
                               boolean coldStartBaseline,
                               String forecastComment,
                               String anomalyComment,
                               PiggyTone tone) {
            this.forecast = forecast;
            this.anomalies = anomalies != null
                    ? Collections.unmodifiableList(new ArrayList<>(anomalies))
                    : Collections.emptyList();
            this.coldStartBaseline = coldStartBaseline;
            this.forecastComment = forecastComment != null ? forecastComment : "";
            this.anomalyComment = anomalyComment != null ? anomalyComment : "";
            this.tone = tone != null ? tone : PiggyTone.GENZ_PLAYFUL;
        }
    }

    private final GetAllTransactionsUseCase getAllTransactionsUseCase;
    private final IAuthRepository authRepository;
    private final SharedPreferences prefs;
    private final ILeaderboardRepository leaderboardRepository;
    private final GetAllWalletsUseCase getAllWalletsUseCase;
    private final GetCategoriesUseCase getCategoriesUseCase;
    private final GetAllLoansUseCase getAllLoansUseCase;
    private final AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase;
    private final DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase;
    private final ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase;
    private final PiggyPersonaFormatter personaFormatter;
    private final ChatHistoryStore chatHistoryStore;
    private final SearchFriendUseCase searchFriendUseCase;
    private final GetFriendsUseCase getFriendsUseCase;
    private final SendFriendRequestUseCase sendFriendRequestUseCase;
    private final RespondFriendRequestUseCase respondFriendRequestUseCase;
    private final RemoveFriendUseCase removeFriendUseCase;
    private final Executor executor;
    private final LongSupplier clock;
    private final LiveData<List<TransactionModel>> transactionsSource;
    private final LiveData<List<WalletModel>> walletsSource;
    private final LiveData<List<CategoryModel>> categoriesSource;
    private final LiveData<List<LoanModel>> loansSource;
    private final Observer<List<TransactionModel>> transactionsObserver = this::onTransactionsUpdated;
    private final Observer<List<WalletModel>> walletsObserver = this::onWalletsUpdated;
    private final Observer<List<CategoryModel>> categoriesObserver = this::onCategoriesUpdated;
    private final Observer<List<LoanModel>> loansObserver = this::onLoansUpdated;
    private final SharedPreferences.OnSharedPreferenceChangeListener currencyPrefListener = this::onCurrencyPreferenceChanged;

    private final MutableLiveData<PiggyUiState> piggyState = new MutableLiveData<>();
    private final MutableLiveData<List<LeaderboardEntry>> leaderboardEntries = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<RankingMetric> currentMetric = new MutableLiveData<>(RankingMetric.STREAK);
    private final MutableLiveData<RankingScope> currentScope = new MutableLiveData<>(RankingScope.GLOBAL);
    private final MutableLiveData<Boolean> isSignedInLiveData = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> isLeaderboardLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> leaderboardError = new MutableLiveData<>(null);
    private final MutableLiveData<List<FriendshipModel>> incomingRequests = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<List<FriendshipModel>> outgoingRequests = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Integer> acceptedFriendCount = new MutableLiveData<>(0);
    private final MutableLiveData<Result<LeaderboardProfileModel>> friendSearchResult = new MutableLiveData<>(null);
    private final MutableLiveData<FriendActionEvent> friendActionEvent = new MutableLiveData<>(null);
    private final MutableLiveData<List<ChatMessage>> chatMessages = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isAiTyping = new MutableLiveData<>(false);
    private final MutableLiveData<PiggyTone> piggyToneLiveData = new MutableLiveData<>(PiggyTone.GENZ_PLAYFUL);
    private final MutableLiveData<InsightsUiState> insightsState = new MutableLiveData<>();

    private final List<LeaderboardProfileModel> remoteGlobalProfiles = new ArrayList<>();
    private final List<FriendshipModel> allFriendships = new ArrayList<>();
    private final Set<Long> activeCheckInDays = new HashSet<>();
    private final List<ChatMessage> messageHistory = new ArrayList<>();
    private final Object chatLock = new Object();
    private final Object poolLock = new Object();

    private List<TransactionModel> latestTransactions = Collections.emptyList();
    private List<WalletModel> latestWallets = Collections.emptyList();
    private List<CategoryModel> latestCategories = Collections.emptyList();
    private List<LoanModel> latestLoans = Collections.emptyList();
    private boolean hasUserSentChat = false;

    private double dailyLimit = DEFAULT_DAILY_BUDGET_LIMIT;
    private double dailySpent = 0.0;
    private int streakDays = 0;
    private int totalSafeDays = 0;
    private String currentUserId = null;
    private String currentUserDisplayName = GUEST_DISPLAY_NAME;
    private String currentUserHandle = GUEST_HANDLE;
    private int speechIndex = 0;
    private RankingMetric metric = RankingMetric.STREAK;
    private RankingScope scope = RankingScope.GLOBAL;
    private PiggyTone piggyTone = PiggyTone.GENZ_PLAYFUL;

    @Inject
    public GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                                 IAuthRepository authRepository,
                                 SharedPreferences prefs,
                                 ILeaderboardRepository leaderboardRepository,
                                 GetAllWalletsUseCase getAllWalletsUseCase,
                                 GetCategoriesUseCase getCategoriesUseCase,
                                 GetAllLoansUseCase getAllLoansUseCase,
                                 AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase,
                                 DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase,
                                 ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase,
                                 PiggyPersonaFormatter personaFormatter,
                                 ChatHistoryStore chatHistoryStore,
                                 SearchFriendUseCase searchFriendUseCase,
                                 GetFriendsUseCase getFriendsUseCase,
                                 SendFriendRequestUseCase sendFriendRequestUseCase,
                                 RespondFriendRequestUseCase respondFriendRequestUseCase,
                                 RemoveFriendUseCase removeFriendUseCase,
                                 ExecutorService executorService) {
        this(getAllTransactionsUseCase, authRepository, prefs,
                leaderboardRepository, getAllWalletsUseCase, getCategoriesUseCase,
                getAllLoansUseCase, analyzeFinancialQueryUseCase, detectSpendingAnomaliesUseCase,
                forecastMonthlySpendingUseCase, personaFormatter, chatHistoryStore,
                searchFriendUseCase, getFriendsUseCase, sendFriendRequestUseCase,
                respondFriendRequestUseCase, removeFriendUseCase,
                executorService, System::currentTimeMillis);
    }

    GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                          IAuthRepository authRepository,
                          SharedPreferences prefs,
                          ILeaderboardRepository leaderboardRepository,
                          GetAllWalletsUseCase getAllWalletsUseCase,
                          GetCategoriesUseCase getCategoriesUseCase,
                          AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase,
                          DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase,
                          ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase,
                          PiggyPersonaFormatter personaFormatter,
                          ChatHistoryStore chatHistoryStore,
                          Executor executor,
                          LongSupplier clock) {
        this(getAllTransactionsUseCase, authRepository, prefs,
                leaderboardRepository, getAllWalletsUseCase, getCategoriesUseCase,
                null, analyzeFinancialQueryUseCase, detectSpendingAnomaliesUseCase,
                forecastMonthlySpendingUseCase, personaFormatter, chatHistoryStore,
                null, null, null, null, null,
                executor, clock);
    }

    GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                          IAuthRepository authRepository,
                          SharedPreferences prefs,
                          ILeaderboardRepository leaderboardRepository,
                          GetAllWalletsUseCase getAllWalletsUseCase,
                          GetCategoriesUseCase getCategoriesUseCase,
                          AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase,
                          DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase,
                          ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase,
                          PiggyPersonaFormatter personaFormatter,
                          ChatHistoryStore chatHistoryStore,
                          SearchFriendUseCase searchFriendUseCase,
                          GetFriendsUseCase getFriendsUseCase,
                          SendFriendRequestUseCase sendFriendRequestUseCase,
                          RespondFriendRequestUseCase respondFriendRequestUseCase,
                          RemoveFriendUseCase removeFriendUseCase,
                          Executor executor,
                          LongSupplier clock) {
        this(getAllTransactionsUseCase, authRepository, prefs,
                leaderboardRepository, getAllWalletsUseCase, getCategoriesUseCase,
                null, analyzeFinancialQueryUseCase, detectSpendingAnomaliesUseCase,
                forecastMonthlySpendingUseCase, personaFormatter, chatHistoryStore,
                searchFriendUseCase, getFriendsUseCase, sendFriendRequestUseCase,
                respondFriendRequestUseCase, removeFriendUseCase,
                executor, clock);
    }

    GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                          IAuthRepository authRepository,
                          SharedPreferences prefs,
                          ILeaderboardRepository leaderboardRepository,
                          GetAllWalletsUseCase getAllWalletsUseCase,
                          GetCategoriesUseCase getCategoriesUseCase,
                          GetAllLoansUseCase getAllLoansUseCase,
                          AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase,
                          DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase,
                          ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase,
                          PiggyPersonaFormatter personaFormatter,
                          ChatHistoryStore chatHistoryStore,
                          SearchFriendUseCase searchFriendUseCase,
                          GetFriendsUseCase getFriendsUseCase,
                          SendFriendRequestUseCase sendFriendRequestUseCase,
                          RespondFriendRequestUseCase respondFriendRequestUseCase,
                          RemoveFriendUseCase removeFriendUseCase,
                          Executor executor,
                          LongSupplier clock) {
        this.getAllTransactionsUseCase = getAllTransactionsUseCase;
        this.authRepository = authRepository;
        this.prefs = prefs;
        this.leaderboardRepository = leaderboardRepository;
        this.getAllWalletsUseCase = getAllWalletsUseCase;
        this.getCategoriesUseCase = getCategoriesUseCase;
        this.getAllLoansUseCase = getAllLoansUseCase;
        this.analyzeFinancialQueryUseCase = analyzeFinancialQueryUseCase;
        this.detectSpendingAnomaliesUseCase = detectSpendingAnomaliesUseCase;
        this.forecastMonthlySpendingUseCase = forecastMonthlySpendingUseCase;
        this.personaFormatter = personaFormatter != null ? personaFormatter : new PiggyPersonaFormatter();
        this.chatHistoryStore = chatHistoryStore;
        this.searchFriendUseCase = searchFriendUseCase;
        this.getFriendsUseCase = getFriendsUseCase;
        this.sendFriendRequestUseCase = sendFriendRequestUseCase;
        this.respondFriendRequestUseCase = respondFriendRequestUseCase;
        this.removeFriendUseCase = removeFriendUseCase;
        this.executor = executor != null ? executor : Runnable::run;
        this.clock = clock != null ? clock : System::currentTimeMillis;

        if (prefs != null && prefs.contains(KEY_DAILY_BUDGET_LIMIT)) {
            long bits = prefs.getLong(KEY_DAILY_BUDGET_LIMIT, Double.doubleToRawLongBits(DEFAULT_DAILY_BUDGET_LIMIT));
            double loaded = Double.longBitsToDouble(bits);
            if (loaded > 0) {
                this.dailyLimit = loaded;
            }
        }
        if (prefs != null) {
            this.piggyTone = PiggyTone.fromKey(prefs.getString(KEY_PIGGY_TONE, null));
            prefs.registerOnSharedPreferenceChangeListener(currencyPrefListener);
        }
        this.piggyToneLiveData.setValue(this.piggyTone);

        loadActiveCheckInDays();
        addActiveCheckInDay(this.clock.getAsLong());

        refreshUserIdentityInternal();
        publishPiggyState();
        publishLeaderboard();
        restoreOrSeedChatHistory();

        this.transactionsSource = getAllTransactionsUseCase != null ? getAllTransactionsUseCase.execute() : null;
        if (this.transactionsSource != null) {
            this.transactionsSource.observeForever(transactionsObserver);
        }
        this.walletsSource = getAllWalletsUseCase != null ? getAllWalletsUseCase.execute() : null;
        if (this.walletsSource != null) {
            this.walletsSource.observeForever(walletsObserver);
        }
        this.categoriesSource = getCategoriesUseCase != null ? getCategoriesUseCase.execute("ALL") : null;
        if (this.categoriesSource != null) {
            this.categoriesSource.observeForever(categoriesObserver);
        }
        this.loansSource = getAllLoansUseCase != null ? getAllLoansUseCase.execute() : null;
        if (this.loansSource != null) {
            this.loansSource.observeForever(loansObserver);
        }
        recomputeInsights();
    }

    @Override
    protected void onCleared() {
        if (prefs != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(currencyPrefListener);
        }
        if (transactionsSource != null) {
            transactionsSource.removeObserver(transactionsObserver);
        }
        if (walletsSource != null) {
            walletsSource.removeObserver(walletsObserver);
        }
        if (categoriesSource != null) {
            categoriesSource.removeObserver(categoriesObserver);
        }
        if (loansSource != null) {
            loansSource.removeObserver(loansObserver);
        }
        super.onCleared();
    }

    public static Mood computeMood(double dailySpent) {
        return computeMood(dailySpent, DEFAULT_DAILY_BUDGET_LIMIT);
    }

    public static Mood computeMood(double dailySpent, double dailyLimit) {
        double safeLimit = dailyLimit > 0 ? dailyLimit : DEFAULT_DAILY_BUDGET_LIMIT;
        if (dailySpent <= safeLimit * HAPPY_RATIO) {
            return Mood.HAPPY;
        }
        if (dailySpent <= safeLimit) {
            return Mood.WORRIED;
        }
        return Mood.SAD;
    }

    public static EvolutionStage computeStage(int streakDays) {
        if (streakDays < 7) {
            return EvolutionStage.BABY;
        }
        if (streakDays < 21) {
            return EvolutionStage.STUDENT;
        }
        if (streakDays < 50) {
            return EvolutionStage.ADULT;
        }
        return EvolutionStage.ROYAL;
    }

    public LiveData<PiggyUiState> getPiggyState() {
        return piggyState;
    }

    public LiveData<List<LeaderboardEntry>> getLeaderboardEntries() {
        return leaderboardEntries;
    }

    public LiveData<RankingMetric> getCurrentMetric() {
        return currentMetric;
    }

    public LiveData<RankingScope> getCurrentScope() {
        return currentScope;
    }

    public LiveData<Boolean> getIsSignedIn() {
        return isSignedInLiveData;
    }

    public LiveData<Boolean> getIsLeaderboardLoading() {
        return isLeaderboardLoading;
    }

    public LiveData<String> getLeaderboardError() {
        return leaderboardError;
    }

    public LiveData<List<FriendshipModel>> getIncomingRequests() {
        return incomingRequests;
    }

    public LiveData<List<FriendshipModel>> getOutgoingRequests() {
        return outgoingRequests;
    }

    public LiveData<Integer> getAcceptedFriendCount() {
        return acceptedFriendCount;
    }

    public LiveData<Result<LeaderboardProfileModel>> getFriendSearchResult() {
        return friendSearchResult;
    }

    public LiveData<FriendActionEvent> getFriendActionEvent() {
        return friendActionEvent;
    }

    public void clearFriendActionEvent() {
        friendActionEvent.setValue(null);
    }

    public void clearFriendSearchResult() {
        friendSearchResult.setValue(null);
    }

    public FriendshipModel findFriendshipByUserId(String userId) {
        if (userId == null) {
            return null;
        }
        synchronized (poolLock) {
            for (FriendshipModel f : allFriendships) {
                if (f != null && userId.equals(f.getOtherUserId())) {
                    return f;
                }
            }
        }
        return null;
    }

    public LiveData<List<ChatMessage>> getChatMessages() {
        return chatMessages;
    }

    public LiveData<Boolean> getIsAiTyping() {
        return isAiTyping;
    }

    public LiveData<PiggyTone> getPiggyTone() {
        return piggyToneLiveData;
    }

    public LiveData<InsightsUiState> getInsightsState() {
        return insightsState;
    }

    public void setPiggyTone(PiggyTone newTone) {
        PiggyTone safeTone = newTone != null ? newTone : PiggyTone.GENZ_PLAYFUL;
        if (this.piggyTone == safeTone) {
            return;
        }
        this.piggyTone = safeTone;
        this.speechIndex = 0;
        piggyToneLiveData.setValue(safeTone);
        persistStringPref(KEY_PIGGY_TONE, safeTone.name());
        publishPiggyState();
        if (!hasUserSentChat) {
            seedOrRefreshGreeting();
        }
        recomputeInsights();
    }

    public void clearChatHistory() {
        if (chatHistoryStore != null) {
            chatHistoryStore.clear();
        }
        synchronized (chatLock) {
            messageHistory.clear();
            hasUserSentChat = false;
        }
        seedOrRefreshGreeting();
    }

    public void onPiggyTapped() {
        speechIndex = (speechIndex + 1) % 2;
        publishPiggyState();
    }

    public void setDailyBudgetLimit(double newLimit) {
        if (newLimit <= 0) {
            return;
        }
        this.dailyLimit = newLimit;
        if (prefs != null) {
            SharedPreferences.Editor editor = prefs.edit();
            if (editor != null) {
                editor.putLong(KEY_DAILY_BUDGET_LIMIT, Double.doubleToRawLongBits(newLimit)).apply();
            }
        }
        this.speechIndex = 0;
        recalculateFromTransactions();
    }

    public void refreshUserIdentity() {
        refreshUserIdentityInternal();
        if (currentUserId == null) {
            synchronized (poolLock) {
                remoteGlobalProfiles.clear();
                allFriendships.clear();
            }
            leaderboardError.postValue(null);
            isLeaderboardLoading.postValue(false);
        }
        publishLeaderboard();
    }

    public static double suggestDailyBudget(double monthlyIncome, double fixedExpenses, int savingPercent) {
        if (monthlyIncome <= 0) {
            return DEFAULT_DAILY_BUDGET_LIMIT;
        }
        int pct = Math.max(0, Math.min(80, savingPercent));
        double savings = monthlyIncome * (pct / 100.0);
        double disposable = monthlyIncome - savings - Math.max(0.0, fixedExpenses);
        if (disposable <= 0) {
            return Math.max(20_000.0, Math.round((monthlyIncome * 0.10) / 30.0 / 1000.0) * 1000.0);
        }
        return Math.max(10_000.0, Math.round((disposable / 30.0) / 1000.0) * 1000.0);
    }

    public double getCurrentMonthIncome() {
        Calendar nowCal = Calendar.getInstance();
        nowCal.setTimeInMillis(clock.getAsLong());
        int currentYear = nowCal.get(Calendar.YEAR);
        int currentMonth = nowCal.get(Calendar.MONTH);

        double monthlyIncome = 0.0;
        Calendar txCal = Calendar.getInstance();
        for (TransactionModel t : latestTransactions) {
            if (t == null || t.isDeleted() || t.getTimestamp() == null) {
                continue;
            }
            if (!"INCOME".equalsIgnoreCase(t.getType())) {
                continue;
            }
            txCal.setTimeInMillis(t.getTimestamp().getTime());
            if (txCal.get(Calendar.YEAR) == currentYear && txCal.get(Calendar.MONTH) == currentMonth) {
                monthlyIncome += t.getAmount();
            }
        }
        return monthlyIncome;
    }

    public void recordDailyCheckIn(long epochMillis) {
        addActiveCheckInDay(epochMillis);
        recalculateFromTransactions();
    }

    public void syncLeaderboardWithCloud() {
        UserModel signedUser = authRepository != null ? authRepository.getCurrentUser() : null;
        if (signedUser == null || signedUser.getId() == null || signedUser.getId().trim().isEmpty()) {
            synchronized (poolLock) {
                remoteGlobalProfiles.clear();
                allFriendships.clear();
            }
            leaderboardError.postValue(null);
            isLeaderboardLoading.postValue(false);
            publishLeaderboard();
            return;
        }
        if (leaderboardRepository == null && getFriendsUseCase == null) {
            return;
        }
        final String userId = signedUser.getId();
        final LeaderboardProfileModel myProfile = new LeaderboardProfileModel(
                userId,
                currentUserDisplayName,
                currentUserHandle,
                streakDays,
                totalSafeDays,
                computeStage(streakDays).name()
        );
        isLeaderboardLoading.postValue(true);
        leaderboardError.postValue(null);

        executor.execute(() -> {
            if (leaderboardRepository != null) {
                leaderboardRepository.upsertMyProfile(myProfile);
            }
            Result<List<LeaderboardProfileModel>> remote = leaderboardRepository != null
                    ? leaderboardRepository.fetchTopProfiles(50)
                    : Result.success(Collections.emptyList());
            Result<List<FriendshipModel>> friendsRes = getFriendsUseCase != null
                    ? getFriendsUseCase.execute()
                    : Result.success(Collections.emptyList());

            boolean remoteOk = remote != null && remote.isSuccess();
            boolean friendsOk = friendsRes != null && friendsRes.isSuccess();

            synchronized (poolLock) {
                if (remoteOk) {
                    remoteGlobalProfiles.clear();
                    if (remote.getData() != null) {
                        remoteGlobalProfiles.addAll(remote.getData());
                    }
                }
                if (friendsOk) {
                    allFriendships.clear();
                    if (friendsRes.getData() != null) {
                        allFriendships.addAll(friendsRes.getData());
                    }
                }
            }

            if (!remoteOk || !friendsOk) {
                String msg = !remoteOk && remote != null && remote.getMessage() != null
                        ? remote.getMessage()
                        : (friendsRes != null && friendsRes.getMessage() != null ? friendsRes.getMessage() : "NETWORK_ERROR");
                leaderboardError.postValue(msg);
            } else {
                leaderboardError.postValue(null);
            }

            publishLeaderboard();
            isLeaderboardLoading.postValue(false);
        });
    }

    public void searchFriendByUsername(String rawHandle) {
        if (searchFriendUseCase == null) {
            friendSearchResult.postValue(Result.error("NETWORK_ERROR", null));
            return;
        }
        friendSearchResult.postValue(Result.loading());
        executor.execute(() -> {
            Result<LeaderboardProfileModel> result = searchFriendUseCase.execute(rawHandle);
            friendSearchResult.postValue(result != null ? result : Result.error(SearchFriendUseCase.ERR_USER_NOT_FOUND, null));
        });
    }

    public void sendFriendRequest(String addresseeUserId, String targetLabel) {
        if (sendFriendRequestUseCase == null) {
            friendActionEvent.postValue(FriendActionEvent.error("NETWORK_ERROR"));
            return;
        }
        executor.execute(() -> {
            Result<FriendshipModel> result = sendFriendRequestUseCase.execute(addresseeUserId);
            if (result != null && result.isSuccess()) {
                friendActionEvent.postValue(FriendActionEvent.success(FriendActionEvent.Type.REQUEST_SENT, targetLabel));
                syncLeaderboardWithCloud();
            } else {
                friendActionEvent.postValue(FriendActionEvent.error(result != null ? result.getMessage() : "NETWORK_ERROR"));
            }
        });
    }

    public void respondFriendRequest(String friendshipId, boolean accept, String targetLabel) {
        if (respondFriendRequestUseCase == null) {
            friendActionEvent.postValue(FriendActionEvent.error("NETWORK_ERROR"));
            return;
        }
        executor.execute(() -> {
            Result<Void> result = respondFriendRequestUseCase.execute(friendshipId, accept);
            if (result != null && result.isSuccess()) {
                FriendActionEvent.Type type = accept
                        ? FriendActionEvent.Type.REQUEST_ACCEPTED
                        : FriendActionEvent.Type.REQUEST_DECLINED;
                friendActionEvent.postValue(FriendActionEvent.success(type, targetLabel));
                syncLeaderboardWithCloud();
            } else {
                friendActionEvent.postValue(FriendActionEvent.error(result != null ? result.getMessage() : "NETWORK_ERROR"));
            }
        });
    }

    public void cancelOrRemoveFriend(String friendshipId, boolean isCancelOutgoing, String targetLabel) {
        if (removeFriendUseCase == null) {
            friendActionEvent.postValue(FriendActionEvent.error("NETWORK_ERROR"));
            return;
        }
        executor.execute(() -> {
            Result<Void> result = removeFriendUseCase.execute(friendshipId);
            if (result != null && result.isSuccess()) {
                FriendActionEvent.Type type = isCancelOutgoing
                        ? FriendActionEvent.Type.REQUEST_CANCELLED
                        : FriendActionEvent.Type.UNFRIENDED;
                friendActionEvent.postValue(FriendActionEvent.success(type, targetLabel));
                syncLeaderboardWithCloud();
            } else {
                friendActionEvent.postValue(FriendActionEvent.error(result != null ? result.getMessage() : "NETWORK_ERROR"));
            }
        });
    }

    public void setRankingMetric(RankingMetric newMetric) {
        if (newMetric == null || this.metric == newMetric) {
            return;
        }
        this.metric = newMetric;
        currentMetric.setValue(newMetric);
        publishLeaderboard();
    }

    public void setRankingScope(RankingScope newScope) {
        if (newScope == null || this.scope == newScope) {
            return;
        }
        this.scope = newScope;
        currentScope.setValue(newScope);
        publishLeaderboard();
    }

    public void sendChatMessage(String rawInput) {
        if (rawInput == null || rawInput.trim().isEmpty()) {
            return;
        }
        String query = rawInput.trim();
        final List<ChatTurn> priorTurnsSnapshot;

        synchronized (chatLock) {
            priorTurnsSnapshot = buildRecentTurnsLocked();
            hasUserSentChat = true;
            messageHistory.add(new ChatMessage(query, true, clock.getAsLong()));
            chatMessages.postValue(new ArrayList<>(messageHistory));
            persistChatHistoryLocked();
        }

        if (analyzeFinancialQueryUseCase == null) {
            return;
        }

        final List<TransactionModel> txSnapshot = new ArrayList<>(latestTransactions);
        final List<WalletModel> walletSnapshot = new ArrayList<>(latestWallets);
        final List<CategoryModel> catSnapshot = new ArrayList<>(latestCategories);
        final List<LoanModel> loanSnapshot = new ArrayList<>(latestLoans);
        final double limitSnapshot = dailyLimit;
        final int streakSnapshot = streakDays;
        final int safeDaysSnapshot = totalSafeDays;
        final PiggyTone toneSnapshot = piggyTone;
        final String symbolSnapshot = activeCurrencySymbol();
        final double rateSnapshot = activeVndPerUnit(symbolSnapshot);
        final long nowSnapshot = clock.getAsLong();

        isAiTyping.postValue(true);

        executor.execute(() -> {
            AnalyzeFinancialQueryUseCase.QueryContext ctx = new AnalyzeFinancialQueryUseCase.QueryContext.Builder()
                    .query(query)
                    .tone(toneSnapshot)
                    .currencySymbol(symbolSnapshot)
                    .currencyRate(rateSnapshot)
                    .transactions(txSnapshot)
                    .wallets(walletSnapshot)
                    .categories(catSnapshot)
                    .loans(loanSnapshot)
                    .recentHistory(priorTurnsSnapshot)
                    .dailyBudgetLimit(limitSnapshot)
                    .streakDays(streakSnapshot)
                    .totalSafeDays(safeDaysSnapshot)
                    .nowMillis(nowSnapshot)
                    .build();

            AiQueryResponse response = analyzeFinancialQueryUseCase.execute(ctx);
            String replyText = response != null ? response.getReplyText() : "";

            synchronized (chatLock) {
                messageHistory.add(new ChatMessage(replyText, false, clock.getAsLong(), null));
                chatMessages.postValue(new ArrayList<>(messageHistory));
                persistChatHistoryLocked();
            }
            isAiTyping.postValue(false);
        });
    }

    private void onTransactionsUpdated(List<TransactionModel> transactions) {
        latestTransactions = transactions != null ? transactions : Collections.emptyList();
        recalculateFromTransactions();
    }

    private void onWalletsUpdated(List<WalletModel> wallets) {
        latestWallets = wallets != null ? wallets : Collections.emptyList();
    }

    private void onCategoriesUpdated(List<CategoryModel> categories) {
        latestCategories = categories != null ? categories : Collections.emptyList();
    }

    private void onLoansUpdated(List<LoanModel> loans) {
        latestLoans = loans != null ? loans : Collections.emptyList();
    }

    private void onCurrencyPreferenceChanged(SharedPreferences sharedPrefs, String key) {
        if (CurrencyFormatter.KEY_CURRENCY_SYMBOL.equals(key) || "rate_updated_at".equals(key)) {
            if (!hasUserSentChat) {
                seedOrRefreshGreeting();
            }
            recomputeInsights();
        }
    }

    private void recalculateFromTransactions() {
        long todayStart = startOfDayMillis(clock.getAsLong());
        Map<Long, Double> expenseByDay = new HashMap<>();
        Set<Long> transactionDays = new HashSet<>();
        long earliestDayStart = Long.MAX_VALUE;

        for (TransactionModel t : latestTransactions) {
            if (t == null || t.isDeleted() || t.getTimestamp() == null) {
                continue;
            }
            long dayStart = startOfDayMillis(t.getTimestamp().getTime());
            if (dayStart > todayStart) {
                continue;
            }
            transactionDays.add(dayStart);
            if (dayStart < earliestDayStart) {
                earliestDayStart = dayStart;
            }
            if (t.getType() == null || "EXPENSE".equalsIgnoreCase(t.getType())) {
                double current = expenseByDay.getOrDefault(dayStart, 0.0);
                expenseByDay.put(dayStart, current + t.getAmount());
            }
        }

        this.dailySpent = expenseByDay.getOrDefault(todayStart, 0.0);

        if (transactionDays.isEmpty()) {
            this.streakDays = 0;
            this.totalSafeDays = 0;
        } else {
            Calendar minCal = Calendar.getInstance();
            minCal.setTimeInMillis(todayStart);
            minCal.add(Calendar.DAY_OF_YEAR, -MAX_LOOKBACK_DAYS);
            long minAllowedStart = startOfDayMillis(minCal.getTimeInMillis());
            if (earliestDayStart < minAllowedStart) {
                earliestDayStart = minAllowedStart;
            }

            int streak = 0;
            int safeDays = 0;
            Calendar cursor = Calendar.getInstance();
            cursor.setTimeInMillis(earliestDayStart);

            while (true) {
                long dayKey = startOfDayMillis(cursor.getTimeInMillis());
                if (dayKey > todayStart) {
                    break;
                }
                boolean isActive = transactionDays.contains(dayKey) || activeCheckInDays.contains(dayKey);
                double spent = expenseByDay.getOrDefault(dayKey, 0.0);
                if (isActive && spent <= dailyLimit) {
                    streak++;
                    safeDays++;
                } else {
                    streak = 0;
                }
                cursor.add(Calendar.DAY_OF_YEAR, 1);
            }

            this.streakDays = streak;
            this.totalSafeDays = safeDays;
        }

        publishPiggyState();
        publishLeaderboard();
        if (!hasUserSentChat) {
            seedOrRefreshGreeting();
        }
        recomputeInsights();
    }

    private void restoreOrSeedChatHistory() {
        if (chatHistoryStore != null) {
            List<ChatHistoryStore.StoredMessage> stored = chatHistoryStore.load();
            if (stored != null && !stored.isEmpty()) {
                synchronized (chatLock) {
                    messageHistory.clear();
                    for (ChatHistoryStore.StoredMessage m : stored) {
                        messageHistory.add(new ChatMessage(m.text, m.isUser, m.timestamp, null));
                        if (m.isUser) {
                            hasUserSentChat = true;
                        }
                    }
                    chatMessages.postValue(new ArrayList<>(messageHistory));
                }
                return;
            }
        }
        seedOrRefreshGreeting();
    }

    private void seedOrRefreshGreeting() {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(clock.getAsLong());
        int hourOfDay = cal.get(Calendar.HOUR_OF_DAY);
        String symbol = activeCurrencySymbol();
        double rate = activeVndPerUnit(symbol);
        String greeting = personaFormatter.formatTimeAwareGreeting(
                piggyTone, hourOfDay, dailySpent, dailyLimit, streakDays, symbol, rate
        );
        synchronized (chatLock) {
            ChatMessage greetingMsg = new ChatMessage(greeting, false, clock.getAsLong());
            if (messageHistory.isEmpty()) {
                messageHistory.add(greetingMsg);
            } else if (!messageHistory.get(0).isUser) {
                messageHistory.set(0, greetingMsg);
            }
            chatMessages.postValue(new ArrayList<>(messageHistory));
        }
    }

    static long startOfDayMillis(long epochMillis) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(epochMillis);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private void refreshUserIdentityInternal() {
        UserModel user = authRepository != null ? authRepository.getCurrentUser() : null;
        if (user != null && user.getId() != null && !user.getId().trim().isEmpty()) {
            currentUserId = user.getId();
            isSignedInLiveData.postValue(true);
            String name = user.getDisplayName();
            if (name != null && !name.trim().isEmpty()) {
                currentUserDisplayName = name.trim();
            } else if (user.getEmail() != null && !user.getEmail().trim().isEmpty()) {
                currentUserDisplayName = user.getEmail().trim();
            } else {
                currentUserDisplayName = GUEST_DISPLAY_NAME;
            }

            String uname = user.getUsername();
            if (uname != null && !uname.trim().isEmpty()) {
                currentUserHandle = formatHandleDisplay(uname);
            } else if (user.getEmail() != null && !user.getEmail().trim().isEmpty()) {
                currentUserHandle = user.getEmail().trim();
            } else {
                currentUserHandle = GUEST_HANDLE;
            }
        } else {
            currentUserId = null;
            isSignedInLiveData.postValue(false);
            currentUserDisplayName = GUEST_DISPLAY_NAME;
            currentUserHandle = GUEST_HANDLE;
        }
    }

    private static String formatHandleDisplay(String raw) {
        if (raw == null) {
            return GUEST_HANDLE;
        }
        String clean = raw.trim();
        while (clean.startsWith("@")) {
            clean = clean.substring(1).trim();
        }
        return clean.isEmpty() ? GUEST_HANDLE : "@" + clean;
    }

    private void loadActiveCheckInDays() {
        if (prefs == null) {
            return;
        }
        Set<String> stored = prefs.getStringSet(KEY_ACTIVE_CHECKIN_DAYS, null);
        if (stored != null) {
            for (String dayStr : stored) {
                try {
                    activeCheckInDays.add(Long.parseLong(dayStr));
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    private void addActiveCheckInDay(long epochMillis) {
        long dayStart = startOfDayMillis(epochMillis);
        if (activeCheckInDays.add(dayStart) && prefs != null) {
            Set<String> serialized = new HashSet<>(activeCheckInDays.size());
            for (Long day : activeCheckInDays) {
                serialized.add(String.valueOf(day));
            }
            SharedPreferences.Editor editor = prefs.edit();
            if (editor != null) {
                editor.putStringSet(KEY_ACTIVE_CHECKIN_DAYS, serialized).apply();
            }
        }
    }

    private static EvolutionStage parseStageOrDefault(String stageStr, int streakDays) {
        if (stageStr != null) {
            try {
                return EvolutionStage.valueOf(stageStr);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return computeStage(streakDays);
    }

    private void publishPiggyState() {
        Mood mood = computeMood(dailySpent, dailyLimit);
        EvolutionStage stage = computeStage(streakDays);
        String speech = personaFormatter.formatMoodSpeech(piggyTone, mood.name(), speechIndex);
        piggyState.setValue(new PiggyUiState(
                dailySpent,
                dailyLimit,
                streakDays,
                totalSafeDays,
                mood,
                stage,
                speech
        ));
    }

    private void recomputeInsights() {
        if (forecastMonthlySpendingUseCase == null && detectSpendingAnomaliesUseCase == null) {
            return;
        }
        final List<TransactionModel> txSnapshot = new ArrayList<>(latestTransactions);
        final double limitSnapshot = dailyLimit;
        final PiggyTone toneSnapshot = piggyTone;
        final String symbolSnapshot = activeCurrencySymbol();
        final double rateSnapshot = activeVndPerUnit(symbolSnapshot);
        final long nowSnapshot = clock.getAsLong();

        executor.execute(() -> {
            SpendingForecast forecast = forecastMonthlySpendingUseCase != null
                    ? forecastMonthlySpendingUseCase.execute(txSnapshot, limitSnapshot, nowSnapshot)
                    : null;
            List<AnomalyReport> anomalies = detectSpendingAnomaliesUseCase != null
                    ? detectSpendingAnomaliesUseCase.execute(txSnapshot, limitSnapshot, nowSnapshot)
                    : Collections.emptyList();
            boolean coldStart = !anomalies.isEmpty()
                    ? anomalies.get(0).isColdStartBaseline()
                    : countValidExpenses(txSnapshot) < COLD_START_MIN_TX;
            String forecastComment = (personaFormatter != null && forecast != null)
                    ? personaFormatter.formatForecast(toneSnapshot, forecast, symbolSnapshot, rateSnapshot)
                    : "";
            String anomalyComment = personaFormatter != null
                    ? personaFormatter.formatAnomalySummary(toneSnapshot, anomalies, coldStart, symbolSnapshot, rateSnapshot)
                    : "";
            insightsState.postValue(new InsightsUiState(
                    forecast,
                    anomalies,
                    coldStart,
                    forecastComment,
                    anomalyComment,
                    toneSnapshot
            ));
        });
    }

    private List<ChatTurn> buildRecentTurnsLocked() {
        List<ChatTurn> turns = new ArrayList<>();
        boolean seenFirstUser = false;
        for (ChatMessage m : messageHistory) {
            if (m == null || m.text == null || m.text.trim().isEmpty()) {
                continue;
            }
            if (!seenFirstUser) {
                if (!m.isUser) {
                    continue;
                }
                seenFirstUser = true;
            }
            turns.add(new ChatTurn(
                    m.isUser ? ChatTurn.ROLE_USER : ChatTurn.ROLE_MODEL,
                    m.text,
                    m.timestamp
            ));
        }
        if (turns.size() > 10) {
            return new ArrayList<>(turns.subList(turns.size() - 10, turns.size()));
        }
        return turns;
    }

    private void persistChatHistoryLocked() {
        if (chatHistoryStore == null) {
            return;
        }
        List<ChatHistoryStore.StoredMessage> stored = new ArrayList<>(messageHistory.size());
        for (ChatMessage msg : messageHistory) {
            stored.add(new ChatHistoryStore.StoredMessage(msg.text, msg.isUser, msg.timestamp, msg.sourceBadge));
        }
        chatHistoryStore.save(stored);
    }

    private String activeCurrencySymbol() {
        return CurrencyFormatter.getSymbol(prefs);
    }

    private double activeVndPerUnit(String symbol) {
        return CurrencyFormatter.vndPerUnit(prefs, symbol);
    }

    private void persistStringPref(String key, String value) {
        if (prefs == null || key == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        if (editor != null) {
            SharedPreferences.Editor chained = editor.putString(key, value);
            (chained != null ? chained : editor).apply();
        }
    }

    private static int countValidExpenses(List<TransactionModel> transactions) {
        int count = 0;
        for (TransactionModel tx : transactions) {
            if (tx != null && !tx.isDeleted() && tx.getTimestamp() != null
                    && "EXPENSE".equalsIgnoreCase(tx.getType())) {
                count++;
            }
        }
        return count;
    }

    private void publishLeaderboard() {
        List<LeaderboardEntry> ranked = new ArrayList<>();
        List<FriendshipModel> incoming = new ArrayList<>();
        List<FriendshipModel> outgoing = new ArrayList<>();
        int acceptedCount = 0;

        synchronized (poolLock) {
            if (currentUserId == null) {
                incomingRequests.postValue(incoming);
                outgoingRequests.postValue(outgoing);
                acceptedFriendCount.postValue(0);
                leaderboardEntries.postValue(ranked);
                return;
            }

            Map<String, FriendshipModel> byOtherUserId = new HashMap<>();
            List<FriendshipModel> acceptedFriends = new ArrayList<>();
            for (FriendshipModel f : allFriendships) {
                if (f == null || f.getOtherUserId() == null) {
                    continue;
                }
                byOtherUserId.put(f.getOtherUserId(), f);
                if (f.getStatus() == FriendshipStatus.PENDING_INCOMING) {
                    incoming.add(f);
                } else if (f.getStatus() == FriendshipStatus.PENDING_OUTGOING) {
                    outgoing.add(f);
                } else if (f.getStatus() == FriendshipStatus.ACCEPTED) {
                    acceptedFriends.add(f);
                }
            }
            acceptedCount = acceptedFriends.size();

            Map<String, LeaderboardProfileModel> globalByUserId = new HashMap<>();
            for (LeaderboardProfileModel p : remoteGlobalProfiles) {
                if (p != null && p.getUserId() != null) {
                    globalByUserId.put(p.getUserId(), p);
                }
            }

            List<LeaderboardEntry> pool = new ArrayList<>();
            if (scope == RankingScope.GLOBAL) {
                pool.add(new LeaderboardEntry(
                        0,
                        currentUserId,
                        currentUserDisplayName,
                        currentUserHandle,
                        streakDays,
                        totalSafeDays,
                        computeStage(streakDays),
                        true,
                        null,
                        null
                ));
                for (LeaderboardProfileModel p : remoteGlobalProfiles) {
                    if (p == null || p.getUserId() == null || currentUserId.equals(p.getUserId())) {
                        continue;
                    }
                    FriendshipModel f = byOtherUserId.get(p.getUserId());
                    String handle = formatHandleDisplay(p.getUsername());
                    String name = p.getDisplayName() != null && !p.getDisplayName().trim().isEmpty()
                            ? p.getDisplayName().trim()
                            : handle;
                    pool.add(new LeaderboardEntry(
                            0,
                            p.getUserId(),
                            name,
                            handle,
                            p.getStreakDays(),
                            p.getTotalSafeDays(),
                            parseStageOrDefault(p.getStage(), p.getStreakDays()),
                            false,
                            f != null ? f.getFriendshipId() : null,
                            f != null ? f.getStatus() : null
                    ));
                }
            } else if (!acceptedFriends.isEmpty()) {
                pool.add(new LeaderboardEntry(
                        0,
                        currentUserId,
                        currentUserDisplayName,
                        currentUserHandle,
                        streakDays,
                        totalSafeDays,
                        computeStage(streakDays),
                        true,
                        null,
                        null
                ));
                for (FriendshipModel friend : acceptedFriends) {
                    LeaderboardProfileModel fresh = globalByUserId.get(friend.getOtherUserId());
                    int friendStreak = fresh != null ? fresh.getStreakDays() : friend.getStreakDays();
                    int friendSafeDays = fresh != null ? fresh.getTotalSafeDays() : friend.getTotalSafeDays();
                    String friendStage = fresh != null ? fresh.getStage() : friend.getStage();
                    String handle = formatHandleDisplay(friend.getUsername());
                    String name = friend.getDisplayName() != null && !friend.getDisplayName().trim().isEmpty()
                            ? friend.getDisplayName().trim()
                            : handle;
                    pool.add(new LeaderboardEntry(
                            0,
                            friend.getOtherUserId(),
                            name,
                            handle,
                            friendStreak,
                            friendSafeDays,
                            parseStageOrDefault(friendStage, friendStreak),
                            false,
                            friend.getFriendshipId(),
                            FriendshipStatus.ACCEPTED
                    ));
                }
            }

            Comparator<LeaderboardEntry> comparator = metric == RankingMetric.STREAK
                    ? (a, b) -> {
                        int c = Integer.compare(b.streakDays, a.streakDays);
                        return c != 0 ? c : Integer.compare(b.totalSafeDays, a.totalSafeDays);
                    }
                    : (a, b) -> {
                        int c = Integer.compare(b.totalSafeDays, a.totalSafeDays);
                        return c != 0 ? c : Integer.compare(b.streakDays, a.streakDays);
                    };
            Collections.sort(pool, comparator);

            for (int i = 0; i < pool.size(); i++) {
                LeaderboardEntry raw = pool.get(i);
                ranked.add(new LeaderboardEntry(
                        i + 1,
                        raw.userId,
                        raw.displayName,
                        raw.username,
                        raw.streakDays,
                        raw.totalSafeDays,
                        raw.stage,
                        raw.isCurrentUser,
                        raw.friendshipId,
                        raw.friendshipStatus
                ));
            }
        }

        incomingRequests.postValue(incoming);
        outgoingRequests.postValue(outgoing);
        acceptedFriendCount.postValue(acceptedCount);
        leaderboardEntries.postValue(ranked);
    }
}
