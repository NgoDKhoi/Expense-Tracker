package com.example.expensetracker.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.example.expensetracker.ExpenseTrackerApplication;
import com.example.expensetracker.MainActivity;
import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.ui.adapter.ChatMessageAdapter;
import com.example.expensetracker.ui.adapter.LeaderboardAdapter;
import com.example.expensetracker.util.CurrencyFormatter;
import com.example.expensetracker.viewmodel.GamificationViewModel;
import com.example.expensetracker.viewmodel.GamificationViewModel.AiEngineMode;
import com.example.expensetracker.viewmodel.GamificationViewModel.PiggyUiState;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import javax.inject.Inject;

/**
 * Messenger Chat Head-style floating popup for the Virtual Piggy Pet & Gemini AI Chatbot.
 */
public class AiAssistantFragment extends Fragment {

    public static final String TAG = "AiAssistantFragment";
    private static final String ARG_ANCHOR_RIGHT = "arg_anchor_right";
    private static final float START_SCALE = 0.18f;
    private static final float PIVOT_INSET_DP = 30f;
    private static final long POP_IN_DURATION_MS = 240L;
    private static final long POP_OUT_DURATION_MS = 180L;
    private static final long SCRIM_DURATION_MS = 180L;
    private static final long DRAWER_ANIM_MS = 180L;

    @Inject
    ViewModelProvider.Factory viewModelFactory;

    private GamificationViewModel viewModel;
    private ChatMessageAdapter chatAdapter;

    private View vAiScrim;
    private LinearLayout llAiPopupContainer;
    private ImageView ivChatTail;
    private LinearLayout llChatWindowCard;
    private FrameLayout flHeaderPiggyBadge;
    private ImageView ivHeaderPiggy;
    private TextView tvHeaderStreakPill;
    private ImageView ivPiggyExpandChevron;
    private TextView tvHeaderBudgetSummary;
    private ProgressBar pbHeaderBudgetMini;
    private LinearLayout llPiggyExpandedPanel;

    private TextView tvStreakCount;
    private TextView tvTotalSafeDays;
    private TextView tvPiggySpeech;
    private FrameLayout flPiggyAvatarContainer;
    private ImageView ivPiggyAvatar;
    private TextView tvPiggyLevelBadge;
    private TextView tvPiggyMoodStatus;
    private TextView tvDailyBudgetAmount;
    private ProgressBar pbDailyBudget;
    private RecyclerView rvPiggyChat;
    private TextView tvTypingIndicator;
    private EditText etChatInput;
    private TextView chipToneGenZ;
    private TextView chipToneSavage;
    private TextView chipToneFormal;
    private TextView tvAiEnginePill;

    private boolean anchorRight = true;
    private boolean isPiggyPanelExpanded = false;
    private boolean isClosing = false;

    public static AiAssistantFragment newInstance(boolean anchorRight) {
        AiAssistantFragment fragment = new AiAssistantFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_ANCHOR_RIGHT, anchorRight);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            anchorRight = getArguments().getBoolean(ARG_ANCHOR_RIGHT, true);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_ai_assistant, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ((ExpenseTrackerApplication) requireActivity().getApplication()).getAppComponent().inject(this);
        viewModel = new ViewModelProvider(requireActivity(), viewModelFactory).get(GamificationViewModel.class);

        bindViews(view);
        applyTailAlignment();
        setupInsets(view);
        setupChatRecyclerView();
        setupInteractions(view);
        observeViewModel();

        if (savedInstanceState == null) {
            playEnterAnimation();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refreshUserIdentity();
        }
    }

    public boolean isClosing() {
        return isClosing;
    }

    /**
     * Plays the reverse Messenger collapse animation back toward the docked chat head before popping.
     */
    public void dismissWithAnimation(@NonNull Runnable onFinished) {
        if (isClosing) {
            return;
        }
        isClosing = true;
        hideSoftKeyboard();

        if (llAiPopupContainer == null || vAiScrim == null) {
            onFinished.run();
            return;
        }

        vAiScrim.animate().cancel();
        llAiPopupContainer.animate().cancel();

        applyPivotFromAnchor();
        vAiScrim.animate()
                .alpha(0f)
                .setDuration(160L)
                .start();
        llAiPopupContainer.animate()
                .scaleX(START_SCALE)
                .scaleY(START_SCALE)
                .alpha(0f)
                .setDuration(POP_OUT_DURATION_MS)
                .setInterpolator(new AccelerateInterpolator(1.3f))
                .withEndAction(onFinished)
                .start();
    }

    private void bindViews(@NonNull View view) {
        vAiScrim = view.findViewById(R.id.v_ai_scrim);
        llAiPopupContainer = view.findViewById(R.id.ll_ai_popup_container);
        ivChatTail = view.findViewById(R.id.iv_chat_tail);
        llChatWindowCard = view.findViewById(R.id.ll_chat_window_card);
        flHeaderPiggyBadge = view.findViewById(R.id.fl_header_piggy_badge);
        ivHeaderPiggy = view.findViewById(R.id.iv_header_piggy);
        tvHeaderStreakPill = view.findViewById(R.id.tv_header_streak_pill);
        ivPiggyExpandChevron = view.findViewById(R.id.iv_piggy_expand_chevron);
        tvHeaderBudgetSummary = view.findViewById(R.id.tv_header_budget_summary);
        pbHeaderBudgetMini = view.findViewById(R.id.pb_header_budget_mini);
        llPiggyExpandedPanel = view.findViewById(R.id.ll_piggy_expanded_panel);

        tvStreakCount = view.findViewById(R.id.tv_streak_count);
        tvTotalSafeDays = view.findViewById(R.id.tv_total_safe_days);
        tvPiggySpeech = view.findViewById(R.id.tv_piggy_speech);
        flPiggyAvatarContainer = view.findViewById(R.id.fl_piggy_avatar_container);
        ivPiggyAvatar = view.findViewById(R.id.iv_piggy_avatar);
        tvPiggyLevelBadge = view.findViewById(R.id.tv_piggy_level_badge);
        tvPiggyMoodStatus = view.findViewById(R.id.tv_piggy_mood_status);
        tvDailyBudgetAmount = view.findViewById(R.id.tv_daily_budget_amount);
        pbDailyBudget = view.findViewById(R.id.pb_daily_budget);
        rvPiggyChat = view.findViewById(R.id.rv_piggy_chat);
        tvTypingIndicator = view.findViewById(R.id.tv_piggy_typing_indicator);
        etChatInput = view.findViewById(R.id.et_chat_input);
        chipToneGenZ = view.findViewById(R.id.chip_tone_genz);
        chipToneSavage = view.findViewById(R.id.chip_tone_savage);
        chipToneFormal = view.findViewById(R.id.chip_tone_formal);
        tvAiEnginePill = view.findViewById(R.id.tv_ai_engine_pill);
    }

    private void applyTailAlignment() {
        if (ivChatTail == null) {
            return;
        }
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) ivChatTail.getLayoutParams();
        int edgeOffset = dp(20);
        if (anchorRight) {
            params.gravity = Gravity.END;
            params.setMarginStart(0);
            params.setMarginEnd(edgeOffset);
        } else {
            params.gravity = Gravity.START;
            params.setMarginStart(edgeOffset);
            params.setMarginEnd(0);
        }
        ivChatTail.setLayoutParams(params);
    }

    private void setupInsets(@NonNull View rootView) {
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets sys = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            boolean imeVisible = windowInsets.isVisible(WindowInsetsCompat.Type.ime());

            if (llAiPopupContainer != null) {
                int padTop = sys.top + dp(70);
                int padLeft = sys.left + dp(12);
                int padRight = sys.right + dp(12);
                int padBottom = imeVisible ? ime.bottom + dp(8) : sys.bottom + dp(20);
                llAiPopupContainer.setPadding(padLeft, padTop, padRight, padBottom);
            }

            if (imeVisible) {
                if (isPiggyPanelExpanded) {
                    setPiggyDrawerExpanded(false, false);
                }
                scrollToLatestMessage();
            }
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void setupChatRecyclerView() {
        LinearLayoutManager layoutManager = new LinearLayoutManager(requireContext());
        layoutManager.setStackFromEnd(true);
        rvPiggyChat.setLayoutManager(layoutManager);
        chatAdapter = new ChatMessageAdapter();
        rvPiggyChat.setAdapter(chatAdapter);
        rvPiggyChat.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b < ob) {
                scrollToLatestMessage();
            }
        });
    }

    private void setupInteractions(@NonNull View view) {
        vAiScrim.setOnClickListener(v -> requestClose());
        view.findViewById(R.id.btn_piggy_close).setOnClickListener(v -> requestClose());
        View btnClearChat = view.findViewById(R.id.btn_clear_chat);
        if (btnClearChat != null) {
            btnClearChat.setOnClickListener(v -> showClearChatConfirmDialog());
        }
        view.findViewById(R.id.ll_piggy_header_toggle).setOnClickListener(v ->
                setPiggyDrawerExpanded(!isPiggyPanelExpanded, true));

        flPiggyAvatarContainer.setOnClickListener(v -> {
            flPiggyAvatarContainer.animate().cancel();
            flPiggyAvatarContainer.animate()
                    .scaleX(0.86f)
                    .scaleY(0.86f)
                    .setDuration(90)
                    .withEndAction(() -> flPiggyAvatarContainer.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setInterpolator(new OvershootInterpolator(2.0f))
                            .setDuration(220)
                            .start())
                    .start();

            tvPiggySpeech.animate().cancel();
            tvPiggySpeech.setAlpha(0.4f);
            tvPiggySpeech.animate().alpha(1.0f).setDuration(180).start();

            viewModel.onPiggyTapped();
        });

        view.findViewById(R.id.btn_edit_daily_limit).setOnClickListener(v -> showEditDailyLimitDialog());

        view.findViewById(R.id.chip_prompt_today).setOnClickListener(v ->
                viewModel.sendChatMessage(getString(R.string.chip_prompt_today)));
        view.findViewById(R.id.chip_prompt_top_category).setOnClickListener(v ->
                viewModel.sendChatMessage(getString(R.string.chip_prompt_top_category)));
        view.findViewById(R.id.chip_prompt_streak_tips).setOnClickListener(v ->
                viewModel.sendChatMessage(getString(R.string.chip_prompt_streak_tips)));
        view.findViewById(R.id.chip_prompt_wallet_health).setOnClickListener(v ->
                viewModel.sendChatMessage(getString(R.string.chip_prompt_wallet_health)));
        view.findViewById(R.id.chip_prompt_anomaly).setOnClickListener(v ->
                viewModel.sendChatMessage(getString(R.string.chip_prompt_anomaly_query)));
        view.findViewById(R.id.chip_prompt_forecast).setOnClickListener(v ->
                viewModel.sendChatMessage(getString(R.string.chip_prompt_forecast_query)));
        View chipFoodSuggest = view.findViewById(R.id.chip_prompt_food_suggest);
        if (chipFoodSuggest != null) {
            chipFoodSuggest.setOnClickListener(v ->
                    viewModel.sendChatMessage(getString(R.string.chip_prompt_food_suggest_query)));
        }
        View chipBuyAdvice = view.findViewById(R.id.chip_prompt_buy_advice);
        if (chipBuyAdvice != null) {
            chipBuyAdvice.setOnClickListener(v ->
                    viewModel.sendChatMessage(getString(R.string.chip_prompt_buy_advice_query)));
        }

        if (chipToneGenZ != null) {
            chipToneGenZ.setOnClickListener(v -> viewModel.setPiggyTone(PiggyTone.GENZ_PLAYFUL));
        }
        if (chipToneSavage != null) {
            chipToneSavage.setOnClickListener(v -> viewModel.setPiggyTone(PiggyTone.SAVAGE_ROAST));
        }
        if (chipToneFormal != null) {
            chipToneFormal.setOnClickListener(v -> viewModel.setPiggyTone(PiggyTone.FORMAL));
        }
        if (tvAiEnginePill != null) {
            tvAiEnginePill.setOnClickListener(v ->
                    Toast.makeText(requireContext(), R.string.ai_engine_settings_hint, Toast.LENGTH_LONG).show());
        }

        view.findViewById(R.id.btn_send_chat).setOnClickListener(v -> submitChatInput());

        etChatInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitChatInput();
                return true;
            }
            return false;
        });
    }

    private void playEnterAnimation() {
        if (llAiPopupContainer == null || vAiScrim == null) {
            return;
        }
        vAiScrim.setAlpha(0f);
        llAiPopupContainer.setAlpha(0f);
        llAiPopupContainer.post(() -> {
            if (!isAdded() || llAiPopupContainer == null || vAiScrim == null) {
                return;
            }
            applyPivotFromAnchor();
            llAiPopupContainer.setScaleX(START_SCALE);
            llAiPopupContainer.setScaleY(START_SCALE);

            vAiScrim.animate()
                    .alpha(1f)
                    .setDuration(SCRIM_DURATION_MS)
                    .start();
            llAiPopupContainer.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(POP_IN_DURATION_MS)
                    .setInterpolator(new OvershootInterpolator(0.75f))
                    .start();
        });
    }

    private void applyPivotFromAnchor() {
        if (llAiPopupContainer == null) {
            return;
        }
        int width = llAiPopupContainer.getWidth();
        float inset = dp(PIVOT_INSET_DP);
        float pivotX = anchorRight ? Math.max(0f, width - inset) : inset;
        llAiPopupContainer.setPivotX(pivotX);
        llAiPopupContainer.setPivotY(0f);
    }

    private void setPiggyDrawerExpanded(boolean expanded, boolean animate) {
        isPiggyPanelExpanded = expanded;
        if (llPiggyExpandedPanel == null || ivPiggyExpandChevron == null) {
            return;
        }
        if (animate && llChatWindowCard != null) {
            AutoTransition transition = new AutoTransition();
            transition.setDuration(DRAWER_ANIM_MS);
            TransitionManager.beginDelayedTransition(llChatWindowCard, transition);
        }
        llPiggyExpandedPanel.setVisibility(expanded ? View.VISIBLE : View.GONE);
        float targetRotation = expanded ? 180f : 0f;
        if (animate) {
            ivPiggyExpandChevron.animate().rotation(targetRotation).setDuration(DRAWER_ANIM_MS).start();
        } else {
            ivPiggyExpandChevron.setRotation(targetRotation);
        }
    }

    private void requestClose() {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).closeAiAssistantOverlay();
        } else {
            dismissWithAnimation(() -> {
                if (isAdded() && !getParentFragmentManager().isStateSaved()) {
                    getParentFragmentManager().popBackStack();
                }
            });
        }
    }

    private void hideSoftKeyboard() {
        if (etChatInput == null || getContext() == null) {
            return;
        }
        etChatInput.clearFocus();
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etChatInput.getWindowToken(), 0);
        }
    }

    private void submitChatInput() {
        String text = etChatInput.getText() != null ? etChatInput.getText().toString().trim() : "";
        if (text.isEmpty()) {
            return;
        }
        etChatInput.setText("");
        viewModel.sendChatMessage(text);
    }

    private void showEditDailyLimitDialog() {
        PiggyUiState current = viewModel.getPiggyState().getValue();
        double currentLimit = current != null ? current.dailyLimit : GamificationViewModel.DEFAULT_DAILY_BUDGET_LIMIT;

        int pad = dp(20);
        int gap = dp(10);

        ScrollView scrollView = new ScrollView(requireContext());
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(pad, gap, pad, 0);
        scrollView.addView(layout);

        // Inputs are in the display currency; the limit itself is stored in VND.
        final int decimalInput = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
        final String symbol = CurrencyFormatter.getSymbol(requireContext());
        final String shownLimit = CurrencyFormatter.formatInput(requireContext(), currentLimit);

        EditText inputLimit = new EditText(requireContext());
        inputLimit.setInputType(decimalInput);
        inputLimit.setHint(CurrencyFormatter.inputHint(requireContext()));
        inputLimit.setText(shownLimit);
        inputLimit.setSelection(inputLimit.getText().length());
        layout.addView(inputLimit);

        TextView tvWizardTitle = new TextView(requireContext());
        tvWizardTitle.setText(R.string.piggy_wizard_section_title);
        tvWizardTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.expense_orange));
        tvWizardTitle.setTextSize(14f);
        tvWizardTitle.setPadding(0, gap * 2, 0, gap / 2);
        layout.addView(tvWizardTitle);

        EditText etIncome = new EditText(requireContext());
        etIncome.setInputType(decimalInput);
        etIncome.setHint(getString(R.string.piggy_wizard_income_hint).replace(CurrencyFormatter.SYMBOL_VND, symbol));
        double monthIncome = viewModel.getCurrentMonthIncome();
        if (monthIncome > 0) {
            etIncome.setText(CurrencyFormatter.formatInput(requireContext(), monthIncome));
        }
        layout.addView(etIncome);

        EditText etFixed = new EditText(requireContext());
        etFixed.setInputType(decimalInput);
        etFixed.setHint(getString(R.string.piggy_wizard_fixed_hint).replace(CurrencyFormatter.SYMBOL_VND, symbol));
        layout.addView(etFixed);

        final int[] selectedSavingPct = {20};
        TextView tvSavingLabel = new TextView(requireContext());
        tvSavingLabel.setText(getString(R.string.piggy_wizard_saving_label, selectedSavingPct[0]));
        tvSavingLabel.setTextSize(13f);
        tvSavingLabel.setPadding(0, gap, 0, gap / 2);
        layout.addView(tvSavingLabel);

        ChipGroup savingChips = new ChipGroup(requireContext());
        savingChips.setSingleSelection(true);
        savingChips.setSelectionRequired(true);
        int[] pctOptions = {10, 20, 30};
        for (int pct : pctOptions) {
            Chip chip = new Chip(requireContext());
            chip.setCheckable(true);
            chip.setText(pct + "%");
            if (pct == 20) {
                chip.setChecked(true);
            }
            chip.setOnClickListener(v -> {
                selectedSavingPct[0] = pct;
                tvSavingLabel.setText(getString(R.string.piggy_wizard_saving_label, pct));
            });
            savingChips.addView(chip);
        }
        layout.addView(savingChips);

        MaterialButton btnCalculate = new MaterialButton(requireContext());
        btnCalculate.setText(R.string.piggy_wizard_calc_btn);
        btnCalculate.setOnClickListener(v -> {
            double income = CurrencyFormatter.toVnd(requireContext(), parseDoubleOrZero(etIncome));
            if (income <= 0) {
                etIncome.setError(getString(R.string.msg_invalid_amount));
                return;
            }
            double fixed = CurrencyFormatter.toVnd(requireContext(), parseDoubleOrZero(etFixed));
            double suggested = GamificationViewModel.suggestDailyBudget(income, fixed, selectedSavingPct[0]);
            inputLimit.setText(CurrencyFormatter.formatInput(requireContext(), suggested));
            inputLimit.setSelection(inputLimit.getText().length());
            Toast.makeText(
                    requireContext(),
                    getString(R.string.piggy_wizard_suggested_msg, CurrencyFormatter.formatFull(requireContext(), suggested)),
                    Toast.LENGTH_SHORT
            ).show();
        });
        layout.addView(btnCalculate);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_daily_limit_title)
                .setView(scrollView)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String raw = inputLimit.getText() != null ? inputLimit.getText().toString().trim() : "";
                    try {
                        double parsed = raw.equals(shownLimit)
                                ? currentLimit // untouched: no rounding drift from the currency round-trip
                                : CurrencyFormatter.toVnd(requireContext(), Double.parseDouble(raw));
                        if (parsed > 0) {
                            viewModel.setDailyBudgetLimit(parsed);
                            Toast.makeText(requireContext(), R.string.msg_daily_limit_updated, Toast.LENGTH_SHORT).show();
                            return;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                    Toast.makeText(requireContext(), R.string.msg_invalid_amount, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private static double parseDoubleOrZero(EditText editText) {
        String raw = editText.getText() != null ? editText.getText().toString().trim() : "";
        if (raw.isEmpty()) {
            return 0.0;
        }
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private void observeViewModel() {
        viewModel.getPiggyState().observe(getViewLifecycleOwner(), this::renderPiggyState);
        viewModel.getPiggyTone().observe(getViewLifecycleOwner(), this::renderToneSelection);
        viewModel.getAiEngineMode().observe(getViewLifecycleOwner(), this::renderEnginePill);

        viewModel.getChatMessages().observe(getViewLifecycleOwner(), messages -> {
            chatAdapter.submitMessages(messages);
            if (messages != null && !messages.isEmpty()) {
                scrollToLatestMessage();
            }
        });

        viewModel.getIsAiTyping().observe(getViewLifecycleOwner(), typing -> {
            if (tvTypingIndicator != null) {
                tvTypingIndicator.setVisibility(Boolean.TRUE.equals(typing) ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void scrollToLatestMessage() {
        if (rvPiggyChat == null || chatAdapter == null) {
            return;
        }
        int count = chatAdapter.getItemCount();
        if (count > 0) {
            rvPiggyChat.post(() -> rvPiggyChat.smoothScrollToPosition(count - 1));
        }
    }

    private void renderPiggyState(@Nullable PiggyUiState state) {
        if (state == null) {
            return;
        }
        int moodColor = ContextCompat.getColor(requireContext(), PiggyMoodUiHelper.moodColorRes(state.mood));
        int moodDrawable = PiggyMoodUiHelper.moodDrawableRes(state.mood);
        ColorStateList moodTint = ColorStateList.valueOf(ColorUtils.setAlphaComponent(moodColor, 60));
        ColorStateList barTint = ColorStateList.valueOf(moodColor);

        String spentFormatted = CurrencyFormatter.formatFull(requireContext(), state.dailySpent);
        String limitFormatted = CurrencyFormatter.formatFull(requireContext(), state.dailyLimit);
        String budgetSummary = spentFormatted + " / " + limitFormatted;

        // Compact Header Views
        ivHeaderPiggy.setImageResource(moodDrawable);
        ViewCompat.setBackgroundTintList(flHeaderPiggyBadge, moodTint);
        tvHeaderStreakPill.setText(getString(R.string.piggy_header_streak_short, state.streakDays));
        tvHeaderBudgetSummary.setText(budgetSummary);
        pbHeaderBudgetMini.setProgress(state.budgetProgressPercent);
        pbHeaderBudgetMini.setProgressTintList(barTint);

        // Expandable Drawer Views
        tvStreakCount.setText(getString(R.string.piggy_streak_badge, state.streakDays));
        tvTotalSafeDays.setText(getString(R.string.piggy_total_days_badge, state.totalSafeDays));
        tvPiggySpeech.setText(state.speechBubbleText);
        tvPiggyLevelBadge.setText(LeaderboardAdapter.stageLabel(requireContext(), state.stage));
        ivPiggyAvatar.setImageResource(moodDrawable);
        tvPiggyMoodStatus.setText(PiggyMoodUiHelper.moodTextRes(state.mood));
        tvPiggyMoodStatus.setTextColor(moodColor);
        ViewCompat.setBackgroundTintList(flPiggyAvatarContainer, moodTint);
        pbDailyBudget.setProgress(state.budgetProgressPercent);
        pbDailyBudget.setProgressTintList(barTint);
        tvDailyBudgetAmount.setText(budgetSummary);
    }

    private void renderToneSelection(@Nullable PiggyTone tone) {
        PiggyTone active = tone != null ? tone : PiggyTone.GENZ_PLAYFUL;
        styleToneChip(chipToneGenZ, active == PiggyTone.GENZ_PLAYFUL);
        styleToneChip(chipToneSavage, active == PiggyTone.SAVAGE_ROAST);
        styleToneChip(chipToneFormal, active == PiggyTone.FORMAL);
    }

    private void styleToneChip(@Nullable TextView chip, boolean selected) {
        if (chip == null || getContext() == null) {
            return;
        }
        int selectedBg = ContextCompat.getColor(requireContext(), R.color.expense_orange);
        int selectedText = ContextCompat.getColor(requireContext(), R.color.white);
        int unselectedText = ContextCompat.getColor(requireContext(), R.color.text_secondary);
        chip.setTextColor(selected ? selectedText : unselectedText);
        ViewCompat.setBackgroundTintList(chip, selected ? ColorStateList.valueOf(selectedBg) : null);
    }

    private void showClearChatConfirmDialog() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_clear_chat_title)
                .setMessage(R.string.dialog_clear_chat_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_clear_chat, (dialog, which) -> {
                    viewModel.clearChatHistory();
                    Toast.makeText(requireContext(), R.string.msg_chat_cleared, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void renderEnginePill(@Nullable AiEngineMode mode) {
        if (tvAiEnginePill == null || getContext() == null) {
            return;
        }
        AiEngineMode safeMode = mode != null ? mode : AiEngineMode.HYBRID;
        if (safeMode == AiEngineMode.CLOUD_GEMINI) {
            tvAiEnginePill.setText(R.string.ai_engine_pill_cloud);
            tvAiEnginePill.setTextColor(ContextCompat.getColor(requireContext(), R.color.expense_orange));
        } else if (safeMode == AiEngineMode.HYBRID) {
            tvAiEnginePill.setText(R.string.ai_engine_pill_hybrid);
            tvAiEnginePill.setTextColor(ContextCompat.getColor(requireContext(), R.color.income_green));
        } else {
            tvAiEnginePill.setText(R.string.ai_engine_pill_local);
            tvAiEnginePill.setTextColor(ContextCompat.getColor(requireContext(), R.color.category_transport));
        }
    }

    private int dp(float dp) {
        return Math.round(dp * requireContext().getResources().getDisplayMetrics().density);
    }
}
