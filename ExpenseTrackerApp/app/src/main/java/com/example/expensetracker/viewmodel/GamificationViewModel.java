package com.example.expensetracker.viewmodel;

import android.content.SharedPreferences;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AiQueryResponse;
import com.example.expensetracker.core.domain.model.AiQueryResponse.Source;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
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
import com.example.expensetracker.core.domain.usecase.GetAllTransactionsUseCase;
import com.example.expensetracker.core.domain.usecase.GetAllWalletsUseCase;
import com.example.expensetracker.core.domain.usecase.GetCategoriesUseCase;
import com.example.expensetracker.core.domain.usecase.PiggyPersonaFormatter;
import com.example.expensetracker.core.domain.usecase.SendAiChatPromptUseCase;
import com.example.expensetracker.util.ChatHistoryStore;
import com.example.expensetracker.util.CurrencyFormatter;

import java.text.NumberFormat;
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

    public enum AiEngineMode {
        LOCAL_ONLY,
        HYBRID,
        CLOUD_GEMINI
    }

    public static final double DEFAULT_DAILY_BUDGET_LIMIT = 100_000.0;
    public static final double HAPPY_RATIO = 0.80;
    public static final String KEY_DAILY_BUDGET_LIMIT = "gamification_daily_limit";
    public static final String KEY_ACTIVE_CHECKIN_DAYS = "gamification_active_days";
    public static final String KEY_FRIEND_HANDLES = "gamification_friend_handles";
    public static final String KEY_AI_ENGINE_MODE = "gamification_ai_engine_mode";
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
        public final String displayName;
        public final String username;
        public final int streakDays;
        public final int totalSafeDays;
        public final EvolutionStage stage;
        public final boolean isCurrentUser;
        public final boolean isFriend;

        public LeaderboardEntry(int rank,
                                String displayName,
                                String username,
                                int streakDays,
                                int totalSafeDays,
                                EvolutionStage stage,
                                boolean isCurrentUser,
                                boolean isFriend) {
            this.rank = rank;
            this.displayName = displayName;
            this.username = username;
            this.streakDays = streakDays;
            this.totalSafeDays = totalSafeDays;
            this.stage = stage;
            this.isCurrentUser = isCurrentUser;
            this.isFriend = isFriend;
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

    private static final class FinancialSnapshot {
        final double dailySpent;
        final double dailyLimit;
        final int streakDays;
        final int totalSafeDays;
        final Mood mood;
        final EvolutionStage stage;
        final double monthlyExpense;
        final double monthlyIncome;
        final String topCategoryName;
        final double topCategoryAmount;

        FinancialSnapshot(double dailySpent,
                          double dailyLimit,
                          int streakDays,
                          int totalSafeDays,
                          Mood mood,
                          EvolutionStage stage,
                          double monthlyExpense,
                          double monthlyIncome,
                          String topCategoryName,
                          double topCategoryAmount) {
            this.dailySpent = dailySpent;
            this.dailyLimit = dailyLimit;
            this.streakDays = streakDays;
            this.totalSafeDays = totalSafeDays;
            this.mood = mood;
            this.stage = stage;
            this.monthlyExpense = monthlyExpense;
            this.monthlyIncome = monthlyIncome;
            this.topCategoryName = topCategoryName;
            this.topCategoryAmount = topCategoryAmount;
        }
    }

    private static final String[] HAPPY_SPEECHES = {
            "Ủn ỉn! Hôm nay bạn chi tiêu siêu kỷ luật, bụng mình ấm no rồi! 🐷✨",
            "Tuyệt vời! Bạn vẫn còn dư dả hạn mức ngày, cứ thế phát huy nhé!",
            "Giữ vững chuỗi Streak này để mình sớm lên cấp Hoàng Gia nha!"
    };

    private static final String[] WORRIED_SPEECHES = {
            "Ối! Hôm nay tiêu hơn 80% hạn mức ngày rồi, phanh lại chút bạn ơi! 😅",
            "Cẩn thận nha! Chỉ còn một khoản nhỏ nữa là đứt chuỗi Streak đó!",
            "Hãy cân nhắc kỹ trước khi rút ví chiều tối nay nhé!"
    };

    private static final String[] SAD_SPEECHES = {
            "Hu hu... Hôm nay vượt hạn mức ngày mất rồi, mình đói meo! 😭",
            "Vung tay quá trán rồi! Ngày mai chúng mình cùng làm lại từ đầu nhé!",
            "Hãy kiểm tra lại mục Lịch sử xem khoản nào có thể cắt giảm vào ngày mai nha!"
    };

    private final GetAllTransactionsUseCase getAllTransactionsUseCase;
    private final IAuthRepository authRepository;
    private final SharedPreferences prefs;
    private final SendAiChatPromptUseCase sendAiChatPromptUseCase;
    private final ILeaderboardRepository leaderboardRepository;
    private final GetAllWalletsUseCase getAllWalletsUseCase;
    private final GetCategoriesUseCase getCategoriesUseCase;
    private final AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase;
    private final DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase;
    private final ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase;
    private final PiggyPersonaFormatter personaFormatter;
    private final ChatHistoryStore chatHistoryStore;
    private final Executor executor;
    private final LongSupplier clock;
    private final LiveData<List<TransactionModel>> transactionsSource;
    private final LiveData<List<WalletModel>> walletsSource;
    private final LiveData<List<CategoryModel>> categoriesSource;
    private final Observer<List<TransactionModel>> transactionsObserver = this::onTransactionsUpdated;
    private final Observer<List<WalletModel>> walletsObserver = this::onWalletsUpdated;
    private final Observer<List<CategoryModel>> categoriesObserver = this::onCategoriesUpdated;
    private final SharedPreferences.OnSharedPreferenceChangeListener currencyPrefListener = this::onCurrencyPreferenceChanged;

    private final MutableLiveData<PiggyUiState> piggyState = new MutableLiveData<>();
    private final MutableLiveData<List<LeaderboardEntry>> leaderboardEntries = new MutableLiveData<>();
    private final MutableLiveData<RankingMetric> currentMetric = new MutableLiveData<>(RankingMetric.STREAK);
    private final MutableLiveData<RankingScope> currentScope = new MutableLiveData<>(RankingScope.GLOBAL);
    private final MutableLiveData<List<ChatMessage>> chatMessages = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isAiTyping = new MutableLiveData<>(false);
    private final MutableLiveData<PiggyTone> piggyToneLiveData = new MutableLiveData<>(PiggyTone.GENZ_PLAYFUL);
    private final MutableLiveData<AiEngineMode> aiEngineModeLiveData = new MutableLiveData<>(AiEngineMode.HYBRID);
    private final MutableLiveData<InsightsUiState> insightsState = new MutableLiveData<>();

    private final List<LeaderboardEntry> mockPool = new ArrayList<>();
    private final Set<Long> activeCheckInDays = new HashSet<>();
    private final Set<String> friendHandles = new HashSet<>();
    private final List<ChatMessage> messageHistory = new ArrayList<>();
    private final Object chatLock = new Object();
    private final Object poolLock = new Object();

    private List<TransactionModel> latestTransactions = Collections.emptyList();
    private List<WalletModel> latestWallets = Collections.emptyList();
    private List<CategoryModel> latestCategories = Collections.emptyList();
    private boolean hasUserSentChat = false;

    private double dailyLimit = DEFAULT_DAILY_BUDGET_LIMIT;
    private double dailySpent = 0.0;
    private int streakDays = 0;
    private int totalSafeDays = 0;
    private String currentUserDisplayName = GUEST_DISPLAY_NAME;
    private String currentUserHandle = GUEST_HANDLE;
    private int speechIndex = 0;
    private RankingMetric metric = RankingMetric.STREAK;
    private RankingScope scope = RankingScope.GLOBAL;
    private PiggyTone piggyTone = PiggyTone.GENZ_PLAYFUL;
    private AiEngineMode aiEngineMode = AiEngineMode.HYBRID;

    @Inject
    public GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                                 IAuthRepository authRepository,
                                 SharedPreferences prefs,
                                 SendAiChatPromptUseCase sendAiChatPromptUseCase,
                                 ILeaderboardRepository leaderboardRepository,
                                 GetAllWalletsUseCase getAllWalletsUseCase,
                                 GetCategoriesUseCase getCategoriesUseCase,
                                 AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase,
                                 DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase,
                                 ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase,
                                 PiggyPersonaFormatter personaFormatter,
                                 ChatHistoryStore chatHistoryStore,
                                 ExecutorService executorService) {
        this(getAllTransactionsUseCase, authRepository, prefs, sendAiChatPromptUseCase,
                leaderboardRepository, getAllWalletsUseCase, getCategoriesUseCase,
                analyzeFinancialQueryUseCase, detectSpendingAnomaliesUseCase,
                forecastMonthlySpendingUseCase, personaFormatter, chatHistoryStore,
                executorService, System::currentTimeMillis);
    }

    GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                          IAuthRepository authRepository,
                          SharedPreferences prefs,
                          SendAiChatPromptUseCase sendAiChatPromptUseCase,
                          Executor executor,
                          LongSupplier clock) {
        this(getAllTransactionsUseCase, authRepository, prefs, sendAiChatPromptUseCase,
                null, null, null, null, null, null, null, null, executor, clock);
    }

    GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                          IAuthRepository authRepository,
                          SharedPreferences prefs,
                          SendAiChatPromptUseCase sendAiChatPromptUseCase,
                          ILeaderboardRepository leaderboardRepository,
                          Executor executor,
                          LongSupplier clock) {
        this(getAllTransactionsUseCase, authRepository, prefs, sendAiChatPromptUseCase,
                leaderboardRepository, null, null, null, null, null, null, null, executor, clock);
    }

    GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                          IAuthRepository authRepository,
                          SharedPreferences prefs,
                          SendAiChatPromptUseCase sendAiChatPromptUseCase,
                          ILeaderboardRepository leaderboardRepository,
                          GetAllWalletsUseCase getAllWalletsUseCase,
                          GetCategoriesUseCase getCategoriesUseCase,
                          AnalyzeFinancialQueryUseCase analyzeFinancialQueryUseCase,
                          DetectSpendingAnomaliesUseCase detectSpendingAnomaliesUseCase,
                          ForecastMonthlySpendingUseCase forecastMonthlySpendingUseCase,
                          PiggyPersonaFormatter personaFormatter,
                          Executor executor,
                          LongSupplier clock) {
        this(getAllTransactionsUseCase, authRepository, prefs, sendAiChatPromptUseCase,
                leaderboardRepository, getAllWalletsUseCase, getCategoriesUseCase,
                analyzeFinancialQueryUseCase, detectSpendingAnomaliesUseCase,
                forecastMonthlySpendingUseCase, personaFormatter, null, executor, clock);
    }

    GamificationViewModel(GetAllTransactionsUseCase getAllTransactionsUseCase,
                          IAuthRepository authRepository,
                          SharedPreferences prefs,
                          SendAiChatPromptUseCase sendAiChatPromptUseCase,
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
        this.getAllTransactionsUseCase = getAllTransactionsUseCase;
        this.authRepository = authRepository;
        this.prefs = prefs;
        this.sendAiChatPromptUseCase = sendAiChatPromptUseCase;
        this.leaderboardRepository = leaderboardRepository;
        this.getAllWalletsUseCase = getAllWalletsUseCase;
        this.getCategoriesUseCase = getCategoriesUseCase;
        this.analyzeFinancialQueryUseCase = analyzeFinancialQueryUseCase;
        this.detectSpendingAnomaliesUseCase = detectSpendingAnomaliesUseCase;
        this.forecastMonthlySpendingUseCase = forecastMonthlySpendingUseCase;
        this.personaFormatter = personaFormatter;
        this.chatHistoryStore = chatHistoryStore;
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
            this.aiEngineMode = parseAiEngineMode(prefs.getString(KEY_AI_ENGINE_MODE, null));
            prefs.registerOnSharedPreferenceChangeListener(currencyPrefListener);
        }
        this.piggyToneLiveData.setValue(this.piggyTone);
        this.aiEngineModeLiveData.setValue(this.aiEngineMode);

        loadActiveCheckInDays();
        addActiveCheckInDay(this.clock.getAsLong());
        loadFriendHandles();

        refreshUserIdentityInternal();
        initMockLeaderboard();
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

    public LiveData<List<ChatMessage>> getChatMessages() {
        return chatMessages;
    }

    public LiveData<Boolean> getIsAiTyping() {
        return isAiTyping;
    }

    public LiveData<PiggyTone> getPiggyTone() {
        return piggyToneLiveData;
    }

    public LiveData<AiEngineMode> getAiEngineMode() {
        return aiEngineModeLiveData;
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

    public void setAiEngineMode(AiEngineMode newMode) {
        AiEngineMode safeMode = newMode != null ? newMode : AiEngineMode.HYBRID;
        if (this.aiEngineMode == safeMode) {
            return;
        }
        this.aiEngineMode = safeMode;
        aiEngineModeLiveData.setValue(safeMode);
        persistStringPref(KEY_AI_ENGINE_MODE, safeMode.name());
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
        int variantCount = personaFormatter != null ? 2 : speechesFor(computeMood(dailySpent, dailyLimit)).length;
        speechIndex = (speechIndex + 1) % variantCount;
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
        updateCurrentUserInMockPool();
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
        return buildFinancialSnapshot().monthlyIncome;
    }

    public void recordDailyCheckIn(long epochMillis) {
        addActiveCheckInDay(epochMillis);
        recalculateFromTransactions();
    }

    public boolean addFriendByUsername(String rawHandle) {
        if (rawHandle == null) {
            return false;
        }
        String clean = rawHandle.trim();
        if (clean.length() < 2) {
            return false;
        }
        String normalized = clean.startsWith("@")
                ? clean.toLowerCase(Locale.ROOT)
                : "@" + clean.toLowerCase(Locale.ROOT);
        if (normalized.length() < 3) {
            return false;
        }

        synchronized (poolLock) {
            friendHandles.add(normalized);
            saveFriendHandles();

            boolean found = false;
            for (int i = 0; i < mockPool.size(); i++) {
                LeaderboardEntry e = mockPool.get(i);
                if (e.username != null && e.username.equalsIgnoreCase(normalized)) {
                    mockPool.set(i, new LeaderboardEntry(
                            0,
                            e.displayName,
                            e.username,
                            e.streakDays,
                            e.totalSafeDays,
                            e.stage,
                            e.isCurrentUser,
                            true
                    ));
                    found = true;
                    break;
                }
            }
            if (!found) {
                mockPool.add(new LeaderboardEntry(
                        0,
                        normalized.substring(1),
                        normalized,
                        1,
                        1,
                        EvolutionStage.BABY,
                        false,
                        true
                ));
            }
        }
        publishLeaderboard();
        return true;
    }

    public void syncLeaderboardWithCloud() {
        UserModel signedUser = authRepository != null ? authRepository.getCurrentUser() : null;
        if (leaderboardRepository == null || signedUser == null) {
            return;
        }
        LeaderboardProfileModel myProfile = new LeaderboardProfileModel(
                signedUser.getId(),
                currentUserDisplayName,
                currentUserHandle,
                streakDays,
                totalSafeDays,
                computeStage(streakDays).name()
        );
        executor.execute(() -> {
            leaderboardRepository.upsertMyProfile(myProfile);
            Result<List<LeaderboardProfileModel>> remote = leaderboardRepository.fetchTopProfiles(50);
            if (remote != null && remote.isSuccess() && remote.getData() != null && !remote.getData().isEmpty()) {
                mergeRemoteLeaderboardProfiles(remote.getData(), signedUser);
                publishLeaderboard();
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

        if (analyzeFinancialQueryUseCase != null) {
            final List<TransactionModel> txSnapshot = new ArrayList<>(latestTransactions);
            final List<WalletModel> walletSnapshot = new ArrayList<>(latestWallets);
            final List<CategoryModel> catSnapshot = new ArrayList<>(latestCategories);
            final double limitSnapshot = dailyLimit;
            final int streakSnapshot = streakDays;
            final int safeDaysSnapshot = totalSafeDays;
            final PiggyTone toneSnapshot = piggyTone;
            final AiEngineMode modeSnapshot = aiEngineMode;
            final String symbolSnapshot = activeCurrencySymbol();
            final double rateSnapshot = activeVndPerUnit(symbolSnapshot);
            final long nowSnapshot = clock.getAsLong();

            isAiTyping.postValue(true);

            executor.execute(() -> {
                AnalyzeFinancialQueryUseCase.QueryContext ctx = new AnalyzeFinancialQueryUseCase.QueryContext.Builder()
                        .query(query)
                        .tone(toneSnapshot)
                        .forceCloud(modeSnapshot == AiEngineMode.CLOUD_GEMINI)
                        .allowCloudFallback(modeSnapshot != AiEngineMode.LOCAL_ONLY)
                        .currencySymbol(symbolSnapshot)
                        .currencyRate(rateSnapshot)
                        .transactions(txSnapshot)
                        .wallets(walletSnapshot)
                        .categories(catSnapshot)
                        .recentHistory(priorTurnsSnapshot)
                        .dailyBudgetLimit(limitSnapshot)
                        .streakDays(streakSnapshot)
                        .totalSafeDays(safeDaysSnapshot)
                        .nowMillis(nowSnapshot)
                        .build();

                AiQueryResponse response = analyzeFinancialQueryUseCase.execute(ctx);
                String replyText = response != null ? response.getReplyText() : "";
                String badge = formatSourceBadge(response);

                synchronized (chatLock) {
                    messageHistory.add(new ChatMessage(replyText, false, clock.getAsLong(), badge));
                    chatMessages.postValue(new ArrayList<>(messageHistory));
                    persistChatHistoryLocked();
                }
                isAiTyping.postValue(false);
            });
            return;
        }

        FinancialSnapshot snapshot = buildFinancialSnapshot();
        String systemInstruction = buildSystemInstruction(snapshot);
        String fallbackReply = buildLocalPiggyReply(query, snapshot);

        isAiTyping.postValue(true);

        executor.execute(() -> {
            String reply = fallbackReply;
            if (sendAiChatPromptUseCase != null && sendAiChatPromptUseCase.isConfigured()) {
                Result<String> result = sendAiChatPromptUseCase.execute(systemInstruction, query);
                if (result != null && result.isSuccess()
                        && result.getData() != null
                        && !result.getData().trim().isEmpty()) {
                    reply = result.getData().trim();
                }
            }
            synchronized (chatLock) {
                messageHistory.add(new ChatMessage(reply, false, clock.getAsLong()));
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

        updateCurrentUserInMockPool();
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
                        messageHistory.add(new ChatMessage(m.text, m.isUser, m.timestamp, m.sourceBadge));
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
        String greeting;
        if (personaFormatter != null) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(clock.getAsLong());
            int hourOfDay = cal.get(Calendar.HOUR_OF_DAY);
            String symbol = activeCurrencySymbol();
            double rate = activeVndPerUnit(symbol);
            greeting = personaFormatter.formatTimeAwareGreeting(
                    piggyTone, hourOfDay, dailySpent, dailyLimit, streakDays, symbol, rate
            );
        } else {
            Mood mood = computeMood(dailySpent, dailyLimit);
            String moodText;
            switch (mood) {
                case WORRIED:
                    moodText = "Mình đang hơi lo lắng vì hôm nay bạn tiêu " + formatCurrency(dailySpent)
                            + " / " + formatCurrency(dailyLimit) + " rồi đó 😅.";
                    break;
                case SAD:
                    moodText = "Hu hu, hôm nay bạn tiêu " + formatCurrency(dailySpent)
                            + ", vượt mất hạn mức " + formatCurrency(dailyLimit) + " rồi 😭.";
                    break;
                case HAPPY:
                default:
                    moodText = "Ủn ỉn chào bạn! Hôm nay bạn mới tiêu " + formatCurrency(dailySpent)
                            + " / " + formatCurrency(dailyLimit) + ", giữ Streak " + streakDays + " ngày đỉnh lắm! 🐷✨";
                    break;
            }
            greeting = moodText + " Hỏi mình bất cứ điều gì hoặc chọn gợi ý bên dưới nhé!";
        }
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

    private FinancialSnapshot buildFinancialSnapshot() {
        Calendar nowCal = Calendar.getInstance();
        nowCal.setTimeInMillis(clock.getAsLong());
        int currentYear = nowCal.get(Calendar.YEAR);
        int currentMonth = nowCal.get(Calendar.MONTH);

        double monthlyExpense = 0.0;
        double monthlyIncome = 0.0;
        Map<String, Double> categorySums = new HashMap<>();

        Calendar txCal = Calendar.getInstance();
        for (TransactionModel t : latestTransactions) {
            if (t == null || t.isDeleted() || t.getTimestamp() == null) {
                continue;
            }
            txCal.setTimeInMillis(t.getTimestamp().getTime());
            if (txCal.get(Calendar.YEAR) == currentYear && txCal.get(Calendar.MONTH) == currentMonth) {
                if ("INCOME".equalsIgnoreCase(t.getType())) {
                    monthlyIncome += t.getAmount();
                } else {
                    monthlyExpense += t.getAmount();
                    String cat = (t.getCategory() != null && !t.getCategory().trim().isEmpty())
                            ? t.getCategory().trim()
                            : "Khác";
                    categorySums.put(cat, categorySums.getOrDefault(cat, 0.0) + t.getAmount());
                }
            }
        }

        String topCategoryName = "Chưa có";
        double topCategoryAmount = 0.0;
        for (Map.Entry<String, Double> entry : categorySums.entrySet()) {
            if (entry.getValue() > topCategoryAmount) {
                topCategoryAmount = entry.getValue();
                topCategoryName = entry.getKey();
            }
        }

        return new FinancialSnapshot(
                dailySpent,
                dailyLimit,
                streakDays,
                totalSafeDays,
                computeMood(dailySpent, dailyLimit),
                computeStage(streakDays),
                monthlyExpense,
                monthlyIncome,
                topCategoryName,
                topCategoryAmount
        );
    }

    private static String buildSystemInstruction(FinancialSnapshot s) {
        return "Bạn là Heo Đất AI — trợ lý tài chính cá nhân thông minh, dí dỏm và tận tâm trong ứng dụng Expense Tracker. "
                + "Hãy trả lời ngắn gọn (tối đa 4 câu), thân thiện bằng tiếng Việt (hoặc theo ngôn ngữ câu hỏi) dựa trên số liệu thật sau đây của người dùng:\n"
                + "- Chi tiêu hôm nay: " + formatCurrency(s.dailySpent) + " / Hạn mức ngày: " + formatCurrency(s.dailyLimit) + "\n"
                + "- Tâm trạng Heo: " + s.mood.name() + ", Cấp tiến hóa: " + s.stage.name() + "\n"
                + "- Chuỗi Streak hiện tại: " + s.streakDays + " ngày liên tục, Tổng ngày đạt chuẩn: " + s.totalSafeDays + " ngày\n"
                + "- Tổng chi tiêu tháng này: " + formatCurrency(s.monthlyExpense) + ", Tổng thu nhập tháng này: " + formatCurrency(s.monthlyIncome) + "\n"
                + "- Danh mục chi nhiều nhất tháng: " + s.topCategoryName + " (" + formatCurrency(s.topCategoryAmount) + ")";
    }

    static String buildLocalPiggyReply(String query, FinancialSnapshot s) {
        String q = query.toLowerCase(Locale.ROOT);
        double remainingToday = s.dailyLimit - s.dailySpent;

        if (q.contains("hôm nay") || q.contains("today")) {
            if (remainingToday >= 0) {
                return "📊 Hôm nay bạn đã chi " + formatCurrency(s.dailySpent)
                        + " trên hạn mức " + formatCurrency(s.dailyLimit) + ". "
                        + "Bạn vẫn còn dư " + formatCurrency(remainingToday)
                        + " để giữ an toàn chuỗi Streak " + s.streakDays + " ngày nhé! 🐷";
            } else {
                return "📊 Hôm nay bạn đã chi " + formatCurrency(s.dailySpent)
                        + ", vượt hạn mức " + formatCurrency(Math.abs(remainingToday)) + ". "
                        + "Hạn chế rút ví thêm tối nay và ngày mai khởi động lại chuỗi mới cùng mình nha! 💪";
            }
        }

        if (q.contains("danh mục") || q.contains("tốn") || q.contains("top") || q.contains("category")) {
            if (s.topCategoryAmount <= 0) {
                return "🔥 Tháng này bạn chưa phát sinh khoản chi tiêu nào trong sổ cái, ví vẫn nguyên vẹn 100%! 🐷";
            }
            return "🔥 Trong tháng này, danh mục tốn nhiều nhất của bạn là \"" + s.topCategoryName
                    + "\" với tổng cộng " + formatCurrency(s.topCategoryAmount)
                    + " (trên tổng chi tháng " + formatCurrency(s.monthlyExpense)
                    + "). Thử đặt mục tiêu cắt giảm 15% nhóm này xem sao!";
        }

        if (q.contains("streak") || q.contains("mẹo") || q.contains("tips")) {
            return "💡 Bạn đang có chuỗi Streak " + s.streakDays + " ngày (tổng " + s.totalSafeDays + " ngày đạt chuẩn). "
                    + "Mẹo nhỏ: Hãy giữ mức chi mỗi ngày dưới " + formatCurrency(s.dailyLimit * HAPPY_RATIO)
                    + " (80% hạn mức) để phòng phát sinh đột xuất và giúp mình tiến hóa nhanh hơn! ✨";
        }

        if (q.contains("ví") || q.contains("sức khỏe") || q.contains("tháng") || q.contains("health")) {
            double net = s.monthlyIncome - s.monthlyExpense;
            String netStatus = net >= 0
                    ? "đang dương " + formatCurrency(net) + " (rất tốt!)"
                    : "đang âm " + formatCurrency(Math.abs(net)) + " (cần thắt chặt chi tiêu!)";
            return "🐷 Sức khỏe ví tháng này: Thu nhập " + formatCurrency(s.monthlyIncome)
                    + ", Chi tiêu " + formatCurrency(s.monthlyExpense)
                    + " → Dòng tiền " + netStatus + ".";
        }

        return "🐷 Heo Đất báo cáo nhanh: Hôm nay tiêu " + formatCurrency(s.dailySpent)
                + "/" + formatCurrency(s.dailyLimit)
                + ", Streak " + s.streakDays + " ngày. "
                + "Nhóm tốn nhất tháng là \"" + s.topCategoryName + "\" (" + formatCurrency(s.topCategoryAmount) + "). "
                + "Bạn muốn mình phân tích kỹ mục nào thêm không?";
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
        if (user != null) {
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
                String clean = uname.trim();
                currentUserHandle = clean.startsWith("@") ? clean : "@" + clean;
            } else if (user.getEmail() != null && !user.getEmail().trim().isEmpty()) {
                currentUserHandle = user.getEmail().trim();
            } else {
                currentUserHandle = GUEST_HANDLE;
            }
        } else {
            currentUserDisplayName = GUEST_DISPLAY_NAME;
            currentUserHandle = GUEST_HANDLE;
        }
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

    private void loadFriendHandles() {
        Set<String> stored = prefs != null ? prefs.getStringSet(KEY_FRIEND_HANDLES, null) : null;
        if (stored != null && !stored.isEmpty()) {
            for (String handle : stored) {
                if (handle != null && !handle.trim().isEmpty()) {
                    friendHandles.add(handle.trim().toLowerCase(Locale.ROOT));
                }
            }
        } else {
            friendHandles.add("@minhanh");
            friendHandles.add("@viethoang");
            friendHandles.add("@giahuy");
        }
    }

    private void saveFriendHandles() {
        if (prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        if (editor != null) {
            editor.putStringSet(KEY_FRIEND_HANDLES, new HashSet<>(friendHandles)).apply();
        }
    }

    private void mergeRemoteLeaderboardProfiles(List<LeaderboardProfileModel> remoteProfiles, UserModel signedUser) {
        synchronized (poolLock) {
            for (LeaderboardProfileModel profile : remoteProfiles) {
                if (profile == null || profile.getUsername() == null) {
                    continue;
                }
                String cleanHandle = profile.getUsername().trim();
                String normalizedHandle = cleanHandle.startsWith("@") ? cleanHandle : "@" + cleanHandle;
                boolean isMe = (signedUser != null && signedUser.getId() != null && signedUser.getId().equals(profile.getUserId()))
                        || normalizedHandle.equalsIgnoreCase(currentUserHandle);
                if (isMe) {
                    continue;
                }
                boolean isFriend = friendHandles.contains(normalizedHandle.toLowerCase(Locale.ROOT));
                EvolutionStage stage = parseStageOrDefault(profile.getStage(), profile.getStreakDays());
                LeaderboardEntry entry = new LeaderboardEntry(
                        0,
                        profile.getDisplayName() != null ? profile.getDisplayName() : normalizedHandle,
                        normalizedHandle,
                        profile.getStreakDays(),
                        profile.getTotalSafeDays(),
                        stage,
                        false,
                        isFriend
                );

                boolean replaced = false;
                for (int i = 0; i < mockPool.size(); i++) {
                    LeaderboardEntry existing = mockPool.get(i);
                    if (existing.username != null && existing.username.equalsIgnoreCase(normalizedHandle)) {
                        mockPool.set(i, entry);
                        replaced = true;
                        break;
                    }
                }
                if (!replaced) {
                    mockPool.add(entry);
                }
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

    private void initMockLeaderboard() {
        synchronized (poolLock) {
            mockPool.clear();
            mockPool.add(new LeaderboardEntry(0, "Minh Anh", "@minhanh", 56, 78, EvolutionStage.ROYAL, false, friendHandles.contains("@minhanh")));
            mockPool.add(new LeaderboardEntry(0, "Việt Hoàng", "@viethoang", 28, 64, EvolutionStage.ADULT, false, friendHandles.contains("@viethoang")));
            mockPool.add(new LeaderboardEntry(0, currentUserDisplayName, currentUserHandle, streakDays, totalSafeDays, computeStage(streakDays), true, true));
            mockPool.add(new LeaderboardEntry(0, "Thanh Trúc", "@thanhtruc", 22, 41, EvolutionStage.ADULT, false, friendHandles.contains("@thanhtruc")));
            mockPool.add(new LeaderboardEntry(0, "Quốc Bảo", "@quocbao", 19, 85, EvolutionStage.STUDENT, false, friendHandles.contains("@quocbao")));
            mockPool.add(new LeaderboardEntry(0, "Gia Huy", "@giahuy", 9, 27, EvolutionStage.STUDENT, false, friendHandles.contains("@giahuy")));
            mockPool.add(new LeaderboardEntry(0, "Thảo Vy", "@thaovy", 5, 19, EvolutionStage.BABY, false, friendHandles.contains("@thaovy")));
        }
    }

    private void updateCurrentUserInMockPool() {
        synchronized (poolLock) {
            for (int i = 0; i < mockPool.size(); i++) {
                LeaderboardEntry e = mockPool.get(i);
                if (e.isCurrentUser) {
                    mockPool.set(i, new LeaderboardEntry(
                            0,
                            currentUserDisplayName,
                            currentUserHandle,
                            streakDays,
                            totalSafeDays,
                            computeStage(streakDays),
                            true,
                            e.isFriend
                    ));
                    break;
                }
            }
        }
    }

    private void publishPiggyState() {
        Mood mood = computeMood(dailySpent, dailyLimit);
        EvolutionStage stage = computeStage(streakDays);
        String speech;
        if (personaFormatter != null) {
            speech = personaFormatter.formatMoodSpeech(piggyTone, mood.name(), speechIndex);
        } else {
            String[] speeches = speechesFor(mood);
            speech = speeches[speechIndex % speeches.length];
        }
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

    private static AiEngineMode parseAiEngineMode(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return AiEngineMode.HYBRID;
        }
        try {
            return AiEngineMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return AiEngineMode.HYBRID;
        }
    }

    private static String formatSourceBadge(AiQueryResponse response) {
        if (response == null) {
            return "🐷 Offline";
        }
        if (response.getSource() == Source.LOCAL_TFLITE) {
            int confPct = Math.round(response.getConfidence() * 100f);
            return "⚡ Local TFLite • " + response.getLatencyMs() + "ms • " + confPct + "%";
        }
        if (response.getSource() == Source.GEMINI_CLOUD) {
            return "💬 Heo Bạn Thân • Gemini (" + response.getLatencyMs() + "ms)";
        }
        if (response.getSource() == Source.OFFLINE_COMPANION) {
            return "💬 Offline Buddy";
        }
        return "🐷 Offline";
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
        List<LeaderboardEntry> ranked;
        synchronized (poolLock) {
            List<LeaderboardEntry> filtered = new ArrayList<>();
            for (LeaderboardEntry entry : mockPool) {
                if (scope == RankingScope.GLOBAL || entry.isFriend || entry.isCurrentUser) {
                    filtered.add(entry);
                }
            }

            Comparator<LeaderboardEntry> comparator = metric == RankingMetric.STREAK
                    ? (a, b) -> Integer.compare(b.streakDays, a.streakDays)
                    : (a, b) -> Integer.compare(b.totalSafeDays, a.totalSafeDays);
            Collections.sort(filtered, comparator);

            ranked = new ArrayList<>(filtered.size());
            for (int i = 0; i < filtered.size(); i++) {
                LeaderboardEntry raw = filtered.get(i);
                ranked.add(new LeaderboardEntry(
                        i + 1,
                        raw.displayName,
                        raw.username,
                        raw.streakDays,
                        raw.totalSafeDays,
                        raw.stage,
                        raw.isCurrentUser,
                        raw.isFriend
                ));
            }
        }
        leaderboardEntries.postValue(ranked);
    }

    private static String[] speechesFor(Mood mood) {
        switch (mood) {
            case WORRIED:
                return WORRIED_SPEECHES;
            case SAD:
                return SAD_SPEECHES;
            case HAPPY:
            default:
                return HAPPY_SPEECHES;
        }
    }

    private static String formatCurrency(double amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(0);
        return format.format(amount) + " ₫";
    }
}
