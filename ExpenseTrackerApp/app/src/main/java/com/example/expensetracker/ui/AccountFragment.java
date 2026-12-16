package com.example.expensetracker.ui;

import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.expensetracker.ExpenseTrackerApplication;
import com.example.expensetracker.MainActivity;
import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.core.domain.usecase.DeleteCategoryUseCase;
import com.example.expensetracker.util.CsvExportHelper;
import com.example.expensetracker.util.CurrencyFormatter;
import com.example.expensetracker.viewmodel.AuthViewModel;
import com.example.expensetracker.viewmodel.GamificationViewModel;
import com.example.expensetracker.viewmodel.GamificationViewModel.AiEngineMode;
import com.example.expensetracker.viewmodel.HomeViewModel;
import com.example.expensetracker.widget.ReceiptWidgetProvider;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.inject.Inject;

/**
 * Settings sheet opened from the camera avatar, laid out like Locket's: profile, quick actions,
 * backup status, piggy pet, widget, spending settings, account, support, about and sign out.
 * Guests get a sign-in card instead of the profile and no account / sync / sign-out parts.
 * Open it with {@code new AccountFragment().show(activityFragmentManager, TAG)}.
 */
public class AccountFragment extends BottomSheetDialogFragment {

    public static final String TAG = "account_sheet";

    @Inject
    ViewModelProvider.Factory viewModelFactory;
    private AuthViewModel authViewModel;
    private HomeViewModel homeViewModel;
    private GamificationViewModel gamificationViewModel;

    private View root;
    private List<CategoryModel> latestCategories = new ArrayList<>();
    private List<TransactionModel> latestTransactions = new ArrayList<>();
    private final Map<Long, String> walletNames = new HashMap<>();

    @Override
    public int getTheme() {
        return R.style.ThemeOverlay_ExpenseTracker_SettingsSheet;
    }

    @Override
    public void onStart() {
        super.onStart();
        // Like Locket: the sheet opens tall; dragging it down closes it.
        BottomSheetBehavior<?> behavior = ((BottomSheetDialog) requireDialog()).getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_account, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        root = view;
        ((ExpenseTrackerApplication) requireActivity().getApplication()).getAppComponent().inject(this);
        authViewModel = new ViewModelProvider(this, viewModelFactory).get(AuthViewModel.class);
        homeViewModel = new ViewModelProvider(this, viewModelFactory).get(HomeViewModel.class);
        // Activity scope: the same pet the chat head and leaderboard show.
        gamificationViewModel = new ViewModelProvider(requireActivity(), viewModelFactory).get(GamificationViewModel.class);

        bindStaticRows();

        // Sign-in sheet opened from here reports back on the child manager; pass it on to the camera avatar.
        getChildFragmentManager().setFragmentResultListener(
                AuthFragment.RESULT_AUTH_CHANGED, getViewLifecycleOwner(),
                (key, result) -> {
                    bindUser();
                    getParentFragmentManager().setFragmentResult(AuthFragment.RESULT_AUTH_CHANGED, Bundle.EMPTY);
                });
        view.findViewById(R.id.btn_account_sign_in).setOnClickListener(v ->
                new AuthFragment().show(getChildFragmentManager(), AuthFragment.TAG));

        observeSync();
        observeData();
        bindUser();
    }

    // --- binding ---

    /** Icons, labels and click handlers of every row and quick action. */
    private void bindStaticRows() {
        bindQuick(R.id.quick_sync, R.drawable.ic_set_sync, R.string.settings_quick_sync, v -> authViewModel.syncNow());
        bindQuick(R.id.quick_csv, R.drawable.ic_set_download, R.string.settings_quick_csv, v -> exportCsv());
        bindQuick(R.id.quick_widget, R.drawable.ic_set_widget, R.string.settings_quick_widget, v -> addWidget());
        bindQuick(R.id.quick_share, R.drawable.ic_set_share, R.string.settings_quick_share, v -> shareApp());

        root.findViewById(R.id.card_backup).setOnClickListener(v -> authViewModel.syncNow());
        root.findViewById(R.id.card_piggy).setOnClickListener(v -> openPiggy());
        root.findViewById(R.id.btn_widget_add).setOnClickListener(v -> addWidget());
        root.findViewById(R.id.btn_widget_howto).setOnClickListener(v -> showWidgetHowTo());

        bindRow(R.id.row_currency, R.drawable.ic_set_currency, R.string.settings_row_currency, v -> showCurrencyPickerDialog());
        bindRow(R.id.row_daily_limit, R.drawable.ic_set_target, R.string.settings_row_daily_limit, v -> showDailyLimitDialog());
        bindRow(R.id.row_categories, R.drawable.ic_set_tag, R.string.settings_row_categories, v -> showManageCategoriesDialog());
        bindRow(R.id.row_export, R.drawable.ic_set_file, R.string.settings_row_export, v -> exportCsv());
        bindRow(R.id.row_ai_engine, R.drawable.ic_chat, R.string.settings_row_ai_engine, v -> showAiEngineDialog());

        bindRow(R.id.row_name, R.drawable.ic_set_text, R.string.settings_row_name, v -> showChangeNameDialog());
        bindRow(R.id.row_password, R.drawable.ic_lock, R.string.settings_row_password, v -> showChangePasswordDialog());
        bindRow(R.id.row_email, R.drawable.ic_mail, R.string.settings_row_email, null);

        bindRow(R.id.row_report, R.drawable.ic_set_alert, R.string.settings_row_report,
                v -> emailSupport(R.string.settings_report_subject, true));
        bindRow(R.id.row_suggest, R.drawable.ic_set_suggest, R.string.settings_row_suggest,
                v -> emailSupport(R.string.settings_suggest_subject, false));

        bindRow(R.id.row_share, R.drawable.ic_set_share, R.string.settings_row_share, v -> shareApp());
        bindRow(R.id.row_version, R.drawable.ic_set_info, R.string.settings_row_version, null);
        setRowValue(R.id.row_version, getString(R.string.settings_version_format, appVersion()));
        bindRow(R.id.row_sign_out, R.drawable.ic_set_logout, R.string.settings_row_sign_out, v -> confirmSignOut());

        renderCurrencySummary();
        renderDailyLimit();
        renderAiEngineMode(gamificationViewModel.getAiEngineMode().getValue());
    }

    private void bindQuick(int id, @DrawableRes int icon, @StringRes int label, View.OnClickListener onClick) {
        View quick = root.findViewById(id);
        ((ImageView) quick.findViewById(R.id.quick_icon)).setImageResource(icon);
        ((TextView) quick.findViewById(R.id.quick_label)).setText(label);
        quick.setContentDescription(getString(label));
        quick.setOnClickListener(onClick);
    }

    /** onClick null = an info row: no chevron, not clickable. */
    private void bindRow(int id, @DrawableRes int icon, @StringRes int label, @Nullable View.OnClickListener onClick) {
        View row = root.findViewById(id);
        ((ImageView) row.findViewById(R.id.row_icon)).setImageResource(icon);
        ((TextView) row.findViewById(R.id.row_label)).setText(label);
        row.findViewById(R.id.row_chevron).setVisibility(onClick != null ? View.VISIBLE : View.GONE);
        if (onClick != null) {
            row.setOnClickListener(onClick);
        } else {
            row.setClickable(false);
            row.setBackground(null);
        }
    }

    private void setRowValue(int id, CharSequence value) {
        TextView tv = root.findViewById(id).findViewById(R.id.row_value);
        tv.setText(value);
        tv.setVisibility(value == null || value.length() == 0 ? View.GONE : View.VISIBLE);
    }

    /** Profile for a signed-in user, or the guest header + sign-in card. */
    private void bindUser() {
        UserModel user = authViewModel.getCurrentUser();
        boolean signedIn = user != null;
        TextView initial = root.findViewById(R.id.tv_account_initial);
        TextView name = root.findViewById(R.id.tv_account_name);
        TextView subtitle = root.findViewById(R.id.tv_account_email);

        root.findViewById(R.id.account_avatar).setBackgroundResource(
                signedIn ? R.drawable.bg_settings_avatar_ring : R.drawable.bg_settings_avatar_guest);
        root.findViewById(R.id.iv_account_guest).setVisibility(signedIn ? View.GONE : View.VISIBLE);
        initial.setVisibility(signedIn ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.card_sign_in).setVisibility(signedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.quick_sync).setVisibility(signedIn ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.card_backup).setVisibility(signedIn ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.section_account).setVisibility(signedIn ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.section_sign_out).setVisibility(signedIn ? View.VISIBLE : View.GONE);

        if (!signedIn) {
            name.setText(R.string.settings_guest_title);
            subtitle.setText(R.string.settings_guest_desc);
            return;
        }
        initial.setText(initialOf(user));
        name.setText(user.getDisplayName() == null || user.getDisplayName().isEmpty() ? user.getEmail() : user.getDisplayName());
        String username = user.getUsername();
        subtitle.setText(username == null || username.isEmpty() ? user.getEmail() : "@" + username + " · " + user.getEmail());
        setRowValue(R.id.row_email, user.getEmail());
        TextView email = root.findViewById(R.id.row_email).findViewById(R.id.row_value);
        email.setMaxLines(1);
        email.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        authViewModel.loadSyncInfo();
    }

    // --- live data ---

    private void observeSync() {
        authViewModel.getSyncInfo().observe(getViewLifecycleOwner(), this::renderBackup);
        authViewModel.getSyncNowState().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            if (result.isLoading()) {
                ((TextView) root.findViewById(R.id.tv_backup_detail)).setText(R.string.msg_syncing);
            } else if (result.isSuccess()) {
                Toast.makeText(requireContext(), R.string.msg_sync_done, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(requireContext(), result.getMessage(), Toast.LENGTH_LONG).show();
                renderBackup(authViewModel.getSyncInfo().getValue());
            }
        });
        authViewModel.getSignOutState().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            root.findViewById(R.id.row_sign_out).setEnabled(!result.isLoading());
            if (result.isSuccess()) {
                Toast.makeText(requireContext(), R.string.msg_signed_out, Toast.LENGTH_SHORT).show();
                getParentFragmentManager().setFragmentResult(AuthFragment.RESULT_AUTH_CHANGED, Bundle.EMPTY);
                bindUser();
            } else if (result.isError()) {
                Toast.makeText(requireContext(), getString(R.string.msg_sign_out_sync_failed, result.getMessage()),
                        Toast.LENGTH_LONG).show();
            }
        });
        authViewModel.getProfileState().observe(getViewLifecycleOwner(), result -> {
            if (result == null || result.isLoading()) return;
            if (result.isError()) {
                Toast.makeText(requireContext(), result.getMessage(), Toast.LENGTH_LONG).show();
                return;
            }
            boolean nameChange = result.getData() instanceof UserModel;
            Toast.makeText(requireContext(),
                    nameChange ? R.string.settings_name_updated : R.string.settings_password_updated,
                    Toast.LENGTH_SHORT).show();
            if (nameChange) {
                bindUser();
                getParentFragmentManager().setFragmentResult(AuthFragment.RESULT_AUTH_CHANGED, Bundle.EMPTY);
            }
        });
    }

    private void observeData() {
        homeViewModel.getAllCategories().observe(getViewLifecycleOwner(), categories -> {
            latestCategories = categories != null ? categories : new ArrayList<>();
            setRowValue(R.id.row_categories, getString(R.string.settings_categories_count, latestCategories.size()));
        });
        homeViewModel.getAllExpenses().observe(getViewLifecycleOwner(), list ->
                latestTransactions = list != null ? list : new ArrayList<>());
        homeViewModel.getWallets().observe(getViewLifecycleOwner(), wallets -> {
            walletNames.clear();
            if (wallets != null) {
                for (WalletModel w : wallets) walletNames.put(w.getId(), w.getName());
            }
        });
        gamificationViewModel.getPiggyState().observe(getViewLifecycleOwner(), state -> {
            if (state == null) return;
            ((ImageView) root.findViewById(R.id.iv_piggy_mood)).setImageResource(PiggyMoodUiHelper.moodDrawableRes(state.mood));
            ((TextView) root.findViewById(R.id.tv_piggy_title)).setText(getString(R.string.settings_piggy_title, state.streakDays));
            ((TextView) root.findViewById(R.id.tv_piggy_detail)).setText(getString(R.string.settings_piggy_detail,
                    CurrencyFormatter.formatCompact(requireContext(), state.dailySpent),
                    CurrencyFormatter.formatCompact(requireContext(), state.dailyLimit)));
            renderDailyLimit();
        });
        gamificationViewModel.getAiEngineMode().observe(getViewLifecycleOwner(), this::renderAiEngineMode);
    }

    private void renderBackup(@Nullable AuthViewModel.SyncInfo info) {
        if (info == null) return;
        TextView title = root.findViewById(R.id.tv_backup_title);
        TextView detail = root.findViewById(R.id.tv_backup_detail);
        ImageView icon = root.findViewById(R.id.iv_backup_icon);
        boolean pending = info.pendingChanges > 0;
        int color = ContextCompat.getColor(requireContext(), pending ? R.color.expense_orange : R.color.income_green);
        title.setTextColor(color);
        icon.setImageTintList(ColorStateList.valueOf(color));
        icon.setImageResource(pending ? R.drawable.ic_set_cloud_up : R.drawable.ic_set_cloud_check);
        title.setText(pending ? getString(R.string.settings_backup_pending, info.pendingChanges) : getString(R.string.settings_backup_ok));
        if (pending) {
            detail.setText(R.string.settings_backup_tap);
        } else if (info.lastSyncedAt == 0) {
            detail.setText(R.string.settings_backup_never);
        } else {
            long now = System.currentTimeMillis();
            CharSequence when = now - info.lastSyncedAt < DateUtils.MINUTE_IN_MILLIS
                    ? getString(R.string.sync_just_now)
                    : DateUtils.getRelativeTimeSpanString(info.lastSyncedAt, now, DateUtils.MINUTE_IN_MILLIS);
            detail.setText(getString(R.string.settings_backup_detail, when));
        }
    }

    private void renderCurrencySummary() {
        String symbol = CurrencyFormatter.getSymbol(requireContext());
        if (CurrencyFormatter.SYMBOL_VND.equals(symbol)) {
            setRowValue(R.id.row_currency, getString(R.string.currency_option_vnd));
            return;
        }
        // e.g. "$ · 1 $ = 25,831 ₫"
        String rate = CurrencyFormatter.formatFullWithSymbol(
                Math.round(CurrencyFormatter.vndPerUnit(requireContext(), symbol)), CurrencyFormatter.SYMBOL_VND);
        String when = CurrencyFormatter.getRatesUpdatedAt(requireContext()) > 0
                ? new SimpleDateFormat("dd/MM", Locale.getDefault()).format(new Date(CurrencyFormatter.getRatesUpdatedAt(requireContext())))
                : getString(R.string.currency_rate_estimated);
        setRowValue(R.id.row_currency, symbol + " · 1 " + symbol + " = " + rate + "\n(" + when + ")");
    }

    private void renderDailyLimit() {
        GamificationViewModel.PiggyUiState state = gamificationViewModel.getPiggyState().getValue();
        double limit = state != null ? state.dailyLimit : GamificationViewModel.DEFAULT_DAILY_BUDGET_LIMIT;
        setRowValue(R.id.row_daily_limit, CurrencyFormatter.formatFull(requireContext(), limit));
    }

    private void renderAiEngineMode(@Nullable AiEngineMode mode) {
        AiEngineMode safeMode = mode != null ? mode : AiEngineMode.HYBRID;
        setRowValue(R.id.row_ai_engine, getString(aiEngineShortLabelRes(safeMode)));
    }

    @StringRes
    private static int aiEngineShortLabelRes(AiEngineMode mode) {
        if (mode == AiEngineMode.CLOUD_GEMINI) {
            return R.string.ai_engine_mode_cloud_label;
        }
        if (mode == AiEngineMode.LOCAL_ONLY) {
            return R.string.ai_engine_mode_local_label;
        }
        return R.string.ai_engine_mode_hybrid_label;
    }

    private void showAiEngineDialog() {
        final AiEngineMode[] modes = {
                AiEngineMode.HYBRID,
                AiEngineMode.LOCAL_ONLY,
                AiEngineMode.CLOUD_GEMINI
        };
        final CharSequence[] labels = {
                getString(R.string.ai_engine_mode_hybrid_label) + "\n" + getString(R.string.ai_engine_mode_hybrid_desc),
                getString(R.string.ai_engine_mode_local_label) + "\n" + getString(R.string.ai_engine_mode_local_desc),
                getString(R.string.ai_engine_mode_cloud_label) + "\n" + getString(R.string.ai_engine_mode_cloud_desc)
        };
        AiEngineMode current = gamificationViewModel.getAiEngineMode().getValue();
        int checkedItem = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == current) {
                checkedItem = i;
                break;
            }
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ai_engine_dialog_title)
                .setSingleChoiceItems(labels, checkedItem, (dialog, which) -> {
                    AiEngineMode chosen = modes[which];
                    gamificationViewModel.setAiEngineMode(chosen);
                    renderAiEngineMode(chosen);
                    dialog.dismiss();
                    Toast.makeText(
                            requireContext(),
                            getString(R.string.ai_engine_mode_updated, getString(aiEngineShortLabelRes(chosen))),
                            Toast.LENGTH_SHORT
                    ).show();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    // --- actions ---

    private void openPiggy() {
        dismiss();
        if (requireActivity() instanceof MainActivity) {
            ((MainActivity) requireActivity()).openAiAssistantOverlay();
        }
    }

    private void exportCsv() {
        if (latestTransactions.isEmpty()) {
            Toast.makeText(requireContext(), R.string.msg_export_csv_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        CsvExportHelper.exportAndShareCsv(requireContext(), latestTransactions, walletNames);
    }

    /** Asks the launcher to place the widget (Android 8+); otherwise explains how to add it by hand. */
    private void addWidget() {
        AppWidgetManager manager = AppWidgetManager.getInstance(requireContext());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported()) {
            manager.requestPinAppWidget(new ComponentName(requireContext(), ReceiptWidgetProvider.class), null, null);
        } else {
            showWidgetHowTo();
        }
    }

    private void showWidgetHowTo() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_widget_howto_title)
                .setMessage(R.string.settings_widget_howto_steps)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void shareApp() {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.settings_share_text));
        startActivity(Intent.createChooser(send, getString(R.string.settings_row_share)));
    }

    /** Opens the user's mail app; a bug report also carries the app and device versions. */
    private void emailSupport(@StringRes int subject, boolean withDeviceInfo) {
        String to = getString(R.string.support_email);
        Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(to)))
                .putExtra(Intent.EXTRA_SUBJECT, getString(subject));
        if (withDeviceInfo) {
            mail.putExtra(Intent.EXTRA_TEXT,
                    getString(R.string.settings_report_body, appVersion(), Build.VERSION.RELEASE, Build.MODEL));
        }
        try {
            startActivity(mail);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(requireContext(), R.string.settings_no_email_app, Toast.LENGTH_SHORT).show();
        }
    }

    private String appVersion() {
        try {
            return requireContext().getPackageManager().getPackageInfo(requireContext().getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private EditText dialogInput(@StringRes int hint, int inputType) {
        EditText input = new EditText(requireContext());
        input.setHint(hint);
        input.setInputType(inputType);
        return input;
    }

    private LinearLayout dialogBox(View... children) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        for (View child : children) box.addView(child);
        return box;
    }

    private void showChangeNameDialog() {
        UserModel user = authViewModel.getCurrentUser();
        EditText input = dialogInput(R.string.settings_name_hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        if (user != null) input.setText(user.getDisplayName());
        input.setSelection(input.getText().length());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_row_name)
                .setView(dialogBox(input))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.btn_save, (d, w) -> authViewModel.changeDisplayName(input.getText().toString()))
                .show();
    }

    private void showChangePasswordDialog() {
        int password = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        EditText first = dialogInput(R.string.settings_password_new, password);
        EditText second = dialogInput(R.string.settings_password_confirm, password);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_row_password)
                .setView(dialogBox(first, second))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.btn_save, (d, w) ->
                        authViewModel.changePassword(first.getText().toString(), second.getText().toString()))
                .show();
    }

    /** Typed in the display currency, stored in VND (same as the piggy wizard). */
    private void showDailyLimitDialog() {
        GamificationViewModel.PiggyUiState state = gamificationViewModel.getPiggyState().getValue();
        double current = state != null ? state.dailyLimit : GamificationViewModel.DEFAULT_DAILY_BUDGET_LIMIT;
        String shown = CurrencyFormatter.formatInput(requireContext(), current);
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint(CurrencyFormatter.inputHint(requireContext()));
        input.setText(shown);
        input.setSelection(input.getText().length());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_row_daily_limit)
                .setView(dialogBox(input))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String raw = input.getText().toString().trim();
                    try {
                        double vnd = raw.equals(shown) ? current : CurrencyFormatter.toVnd(requireContext(), Double.parseDouble(raw));
                        if (vnd > 0) {
                            gamificationViewModel.setDailyBudgetLimit(vnd);
                            renderDailyLimit();
                            Toast.makeText(requireContext(), R.string.msg_daily_limit_updated, Toast.LENGTH_SHORT).show();
                            return;
                        }
                    } catch (NumberFormatException ignored) {
                        // falls through to the error toast
                    }
                    Toast.makeText(requireContext(), R.string.msg_invalid_amount, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showCurrencyPickerDialog() {
        final String[] symbols = {
                CurrencyFormatter.SYMBOL_VND,
                CurrencyFormatter.SYMBOL_USD,
                CurrencyFormatter.SYMBOL_EUR
        };
        final String[] labels = {
                getString(R.string.currency_option_vnd),
                getString(R.string.currency_option_usd),
                getString(R.string.currency_option_eur)
        };
        String current = CurrencyFormatter.getSymbol(requireContext());
        int checkedItem = 0;
        for (int i = 0; i < symbols.length; i++) {
            if (symbols[i].equals(current)) {
                checkedItem = i;
                break;
            }
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_currency_title)
                .setSingleChoiceItems(labels, checkedItem, (dialog, which) -> {
                    String chosen = symbols[which];
                    CurrencyFormatter.setSymbol(requireContext(), chosen);
                    if (!CurrencyFormatter.SYMBOL_VND.equals(chosen)) {
                        com.example.expensetracker.di.AppComponent component =
                                ((ExpenseTrackerApplication) requireActivity().getApplication()).getAppComponent();
                        CurrencyFormatter.refreshRatesIfStale(requireContext(), component.exchangeRates(), component.executor(), true);
                    }
                    renderCurrencySummary();
                    renderDailyLimit();
                    dialog.dismiss();
                    Toast.makeText(requireContext(),
                            getString(R.string.msg_currency_updated, chosen),
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showManageCategoriesDialog() {
        List<CategoryModel> categories = new ArrayList<>(latestCategories);
        CharSequence[] items = new CharSequence[categories.size()];
        for (int i = 0; i < categories.size(); i++) {
            CategoryModel cat = categories.get(i);
            boolean custom = DeleteCategoryUseCase.isCustomCategory(cat);
            items[i] = cat.getName() + " [" + cat.getType() + "]" + getString(
                    custom ? R.string.label_category_custom_suffix : R.string.label_category_default_suffix);
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_manage_categories_title)
                .setPositiveButton(R.string.action_add_category, (d, w) -> showAddCategoryBottomSheet())
                .setNegativeButton(R.string.action_cancel, null);

        if (!categories.isEmpty()) {
            builder.setItems(items, (dialog, which) -> {
                CategoryModel picked = categories.get(which);
                if (DeleteCategoryUseCase.isCustomCategory(picked)) {
                    confirmDeleteCategory(picked);
                } else {
                    Toast.makeText(requireContext(), R.string.msg_default_category_protected, Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            builder.setMessage(R.string.label_category);
        }
        builder.show();
    }

    private void confirmDeleteCategory(CategoryModel category) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.dialog_delete_category_title, category.getName()))
                .setMessage(R.string.dialog_delete_category_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (d, w) -> {
                    homeViewModel.deleteCategory(category.getId());
                    Toast.makeText(requireContext(),
                            getString(R.string.msg_category_deleted, category.getName()),
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showAddCategoryBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext(),
                com.google.android.material.R.style.Theme_Design_BottomSheetDialog);
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_category, null);
        dialog.setContentView(dialogView);

        TextInputEditText etName = dialogView.findViewById(R.id.et_new_category_name);
        MaterialButtonToggleGroup typeToggle = dialogView.findViewById(R.id.toggle_dialog_type);
        ChipGroup colorGroup = dialogView.findViewById(R.id.chip_group_colors);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btn_cancel_category);
        MaterialButton btnCreate = dialogView.findViewById(R.id.btn_create_category);

        final String[] presetColors = {
                "#4CAF50", "#2196F3", "#FF9800", "#9C27B0",
                "#E91E63", "#00BCD4", "#FF5722", "#607D8B"
        };
        final String[] selectedColor = {presetColors[0]};

        for (int i = 0; i < presetColors.length; i++) {
            String hex = presetColors[i];
            Chip colorChip = new Chip(requireContext());
            colorChip.setCheckable(true);
            colorChip.setText("   ");
            colorChip.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor(hex)));
            colorChip.setChipStrokeColor(ColorStateList.valueOf(Color.WHITE));
            colorChip.setChipStrokeWidth(3f);
            if (i == 0) {
                colorChip.setChecked(true);
            }
            colorChip.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) {
                    selectedColor[0] = hex;
                }
            });
            colorGroup.addView(colorChip);
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnCreate.setOnClickListener(v -> {
            String name = etName.getText() != null ? etName.getText().toString().trim() : "";
            if (name.isEmpty()) {
                etName.setError(getString(R.string.error_category_name_required));
                return;
            }
            String type = typeToggle.getCheckedButtonId() == R.id.btn_dialog_type_income ? "INCOME" : "EXPENSE";
            homeViewModel.addCategory(name, type, selectedColor[0], "custom");
            dialog.dismiss();
            Toast.makeText(requireContext(), getString(R.string.msg_category_created, name), Toast.LENGTH_SHORT).show();
        });

        dialog.show();
    }

    /** Warns when some changes are not backed up yet, since signing out wipes this device. */
    private void confirmSignOut() {
        AuthViewModel.SyncInfo info = authViewModel.getSyncInfo().getValue();
        int pending = info != null ? info.pendingChanges : 0;
        if (pending > 0) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(getString(R.string.dialog_sign_out_pending_title, pending))
                    .setMessage(R.string.dialog_sign_out_pending_message)
                    .setPositiveButton(R.string.action_sync_then_sign_out, (d, w) -> authViewModel.signOut(true))
                    .setNegativeButton(R.string.action_sign_out_anyway, (d, w) -> authViewModel.signOut(false))
                    .setNeutralButton(R.string.action_cancel, null)
                    .show();
        } else {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.dialog_sign_out_title)
                    .setMessage(R.string.dialog_sign_out_message)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.btn_sign_out, (d, w) -> authViewModel.signOut(false))
                    .show();
        }
    }

    /** First letter of the display name (or email) in upper case, for the avatar. */
    static String initialOf(UserModel user) {
        String source = user.getDisplayName() != null && !user.getDisplayName().trim().isEmpty()
                ? user.getDisplayName().trim()
                : user.getEmail();
        if (source == null || source.isEmpty()) return "?";
        return source.substring(0, source.offsetByCodePoints(0, 1)).toUpperCase();
    }
}
