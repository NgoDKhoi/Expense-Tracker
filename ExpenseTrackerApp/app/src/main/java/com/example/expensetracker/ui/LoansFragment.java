package com.example.expensetracker.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.expensetracker.ExpenseTrackerApplication;
import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.ui.adapter.LoanAdapter;
import com.example.expensetracker.util.CurrencyFormatter;
import com.example.expensetracker.viewmodel.LoansViewModel;
import com.example.expensetracker.viewmodel.LoansViewModel.LoanFilter;
import com.example.expensetracker.viewmodel.LoansViewModel.LoansUiState;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import javax.inject.Inject;

/** Tab 5 of Dashboard: manages personal lend & borrow records with PiggyTone cosmic reminders. */
public class LoansFragment extends Fragment implements LoanAdapter.Listener {

    @Inject
    ViewModelProvider.Factory viewModelFactory;

    private LoansViewModel viewModel;
    private LoanAdapter adapter;

    private TextView tvTraveling;
    private TextView tvInTransit;
    private TextView tvDriftingBadge;
    private MaterialButton btnTabOpen;
    private MaterialButton btnTabSettled;
    private Chip chipAll;
    private Chip chipLend;
    private Chip chipBorrow;
    private Chip chipDrifting;
    private RecyclerView rvLoans;
    private View emptyStateView;
    private TextView tvEmptyTitle;
    private TextView tvEmptyDesc;
    private MaterialButton btnEmptyAction;

    private SharedPreferences currencyPrefs;
    private SharedPreferences.OnSharedPreferenceChangeListener currencyPrefsListener;
    private LoansUiState latestState;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_loans, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ((ExpenseTrackerApplication) requireActivity().getApplication()).getAppComponent().inject(this);
        viewModel = new ViewModelProvider(this, viewModelFactory).get(LoansViewModel.class);

        tvTraveling = view.findViewById(R.id.tv_summary_traveling);
        tvInTransit = view.findViewById(R.id.tv_summary_in_transit);
        tvDriftingBadge = view.findViewById(R.id.tv_summary_drifting_badge);
        btnTabOpen = view.findViewById(R.id.btn_loan_tab_open);
        btnTabSettled = view.findViewById(R.id.btn_loan_tab_settled);
        chipAll = view.findViewById(R.id.chip_filter_all);
        chipLend = view.findViewById(R.id.chip_filter_lend);
        chipBorrow = view.findViewById(R.id.chip_filter_borrow);
        chipDrifting = view.findViewById(R.id.chip_filter_drifting);
        rvLoans = view.findViewById(R.id.rv_loans);
        emptyStateView = view.findViewById(R.id.empty_state_loans);
        tvEmptyTitle = emptyStateView.findViewById(R.id.tv_empty_title);
        tvEmptyDesc = emptyStateView.findViewById(R.id.tv_empty_desc);
        btnEmptyAction = emptyStateView.findViewById(R.id.btn_empty_action);
        ImageView ivEmpty = emptyStateView.findViewById(R.id.iv_empty_icon);
        ivEmpty.setImageResource(R.drawable.ic_loan_flight);

        ImageButton btnAddLoan = view.findViewById(R.id.btn_add_loan);
        btnAddLoan.setOnClickListener(v -> showAddOrEditLoanDialog(null));
        btnEmptyAction.setText(R.string.btn_add_loan);
        btnEmptyAction.setOnClickListener(v -> showAddOrEditLoanDialog(null));

        adapter = new LoanAdapter(this);
        rvLoans.setLayoutManager(new LinearLayoutManager(getContext()));
        rvLoans.setAdapter(adapter);

        btnTabOpen.setOnClickListener(v -> viewModel.setShowOpenTab(true));
        btnTabSettled.setOnClickListener(v -> viewModel.setShowOpenTab(false));

        ChipGroup filterGroup = view.findViewById(R.id.chip_group_loan_filters);
        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip_filter_lend)) {
                viewModel.setFilter(LoanFilter.LEND);
            } else if (checkedIds.contains(R.id.chip_filter_borrow)) {
                viewModel.setFilter(LoanFilter.BORROW);
            } else if (checkedIds.contains(R.id.chip_filter_drifting)) {
                viewModel.setFilter(LoanFilter.DRIFTING);
            } else {
                viewModel.setFilter(LoanFilter.ALL);
            }
        });

        currencyPrefs = requireContext().getSharedPreferences(CurrencyFormatter.PREFS_NAME, Context.MODE_PRIVATE);
        currencyPrefsListener = (p, key) -> {
            if (latestState != null && isAdded()) {
                renderUiState(latestState);
            }
        };
        currencyPrefs.registerOnSharedPreferenceChangeListener(currencyPrefsListener);

        viewModel.getUiState().observe(getViewLifecycleOwner(), state -> {
            if (state != null) {
                latestState = state;
                renderUiState(state);
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (currencyPrefs != null && currencyPrefsListener != null) {
            currencyPrefs.unregisterOnSharedPreferenceChangeListener(currencyPrefsListener);
        }
    }

    private void renderUiState(@NonNull LoansUiState state) {
        Context ctx = requireContext();
        tvTraveling.setText(CurrencyFormatter.formatFull(ctx, state.travelingTotalVnd));
        tvInTransit.setText(CurrencyFormatter.formatFull(ctx, state.inTransitTotalVnd));

        if (state.driftingCount > 0) {
            tvDriftingBadge.setVisibility(View.VISIBLE);
            tvDriftingBadge.setText(getString(R.string.loan_summary_drifting_badge, state.driftingCount));
        } else {
            tvDriftingBadge.setVisibility(View.GONE);
        }

        int activeBg = Color.parseColor("#FF5722");
        int inactiveText = Color.parseColor("#B0B0B0");
        btnTabOpen.setChecked(state.showOpenTab);
        btnTabOpen.setBackgroundTintList(ColorStateList.valueOf(state.showOpenTab ? activeBg : Color.TRANSPARENT));
        btnTabOpen.setTextColor(state.showOpenTab ? Color.WHITE : inactiveText);
        btnTabSettled.setChecked(!state.showOpenTab);
        btnTabSettled.setBackgroundTintList(ColorStateList.valueOf(!state.showOpenTab ? activeBg : Color.TRANSPARENT));
        btnTabSettled.setTextColor(!state.showOpenTab ? Color.WHITE : inactiveText);

        chipDrifting.setVisibility(state.showOpenTab ? View.VISIBLE : View.GONE);
        if (!state.showOpenTab && state.filter == LoanFilter.DRIFTING) {
            chipAll.setChecked(true);
        }

        if (state.loans.isEmpty()) {
            rvLoans.setVisibility(View.GONE);
            emptyStateView.setVisibility(View.VISIBLE);
            tvEmptyTitle.setText(state.showOpenTab ? R.string.empty_loans_open_title : R.string.empty_loans_settled_title);
            tvEmptyDesc.setText(state.showOpenTab ? R.string.empty_loans_open_desc : R.string.empty_loans_settled_desc);
            btnEmptyAction.setVisibility(state.showOpenTab ? View.VISIBLE : View.GONE);
        } else {
            emptyStateView.setVisibility(View.GONE);
            rvLoans.setVisibility(View.VISIBLE);
            adapter.submit(state.loans, state.walletNames, viewModel.currentTimeMillis());
        }
    }

    @Override
    public void onItemClick(LoanModel loan) {
        showAddOrEditLoanDialog(loan);
    }

    @Override
    public void onRemindClick(LoanModel loan) {
        showReminderDialog(loan);
    }

    @Override
    public void onPartialPayClick(LoanModel loan) {
        showPartialPaymentDialog(loan);
    }

    @Override
    public void onSettleClick(LoanModel loan) {
        viewModel.settleLoan(loan.getId());
        Toast.makeText(requireContext(), R.string.msg_loan_settled, Toast.LENGTH_SHORT).show();
    }

    private void showAddOrEditLoanDialog(@Nullable LoanModel editing) {
        List<WalletModel> wallets = viewModel.getWalletsSnapshot();
        if (wallets == null || wallets.isEmpty()) {
            Toast.makeText(requireContext(), R.string.error_wallet_required, Toast.LENGTH_SHORT).show();
            return;
        }

        BottomSheetDialog dialog = new BottomSheetDialog(requireContext(), com.google.android.material.R.style.Theme_Design_BottomSheetDialog);
        View sheet = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_loan, null);
        dialog.setContentView(sheet);

        TextView tvTitle = sheet.findViewById(R.id.tv_dialog_loan_title);
        MaterialButtonToggleGroup toggleType = sheet.findViewById(R.id.toggle_loan_type);
        TextInputEditText etCounterparty = sheet.findViewById(R.id.et_dialog_loan_counterparty);
        TextInputEditText etAmount = sheet.findViewById(R.id.et_dialog_loan_amount);
        MaterialButton btnWallet = sheet.findViewById(R.id.btn_dialog_loan_wallet);
        MaterialButton btnDueDate = sheet.findViewById(R.id.btn_dialog_loan_due_date);
        TextInputEditText etNote = sheet.findViewById(R.id.et_dialog_loan_note);
        MaterialButton btnDelete = sheet.findViewById(R.id.btn_dialog_loan_delete);
        MaterialButton btnCancel = sheet.findViewById(R.id.btn_dialog_loan_cancel);
        MaterialButton btnSave = sheet.findViewById(R.id.btn_dialog_loan_save);

        final long[] selectedWalletId = {wallets.get(0).getId()};
        final long[] selectedDueDate = {editing != null ? editing.getDueDateMillis() : 0L};
        final String prefillAmountText;

        if (editing != null) {
            tvTitle.setText(R.string.dialog_edit_loan_title);
            toggleType.check(editing.getType() == LoanType.BORROW
                    ? R.id.btn_loan_type_borrow
                    : R.id.btn_loan_type_lend);
            etCounterparty.setText(editing.getCounterpartyName());
            prefillAmountText = CurrencyFormatter.formatInput(requireContext(), editing.getAmount());
            etAmount.setText(prefillAmountText);
            if (editing.getNote() != null) etNote.setText(editing.getNote());
            selectedWalletId[0] = editing.getWalletId();
            btnDelete.setVisibility(View.VISIBLE);
        } else {
            prefillAmountText = null;
        }

        Runnable refreshWalletLabel = () -> {
            String label = wallets.get(0).getName();
            for (WalletModel w : wallets) {
                if (w.getId() == selectedWalletId[0]) {
                    label = w.getName();
                    break;
                }
            }
            btnWallet.setText(label);
        };
        refreshWalletLabel.run();

        btnWallet.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(requireContext(), btnWallet);
            for (int i = 0; i < wallets.size(); i++) {
                WalletModel w = wallets.get(i);
                popup.getMenu().add(0, i, i, w.getName() + ": " + CurrencyFormatter.formatCompact(requireContext(), w.getBalance()));
            }
            popup.setOnMenuItemClickListener(item -> {
                selectedWalletId[0] = wallets.get(item.getItemId()).getId();
                refreshWalletLabel.run();
                return true;
            });
            popup.show();
        });

        Runnable refreshDueLabel = () -> {
            if (selectedDueDate[0] > 0) {
                btnDueDate.setText(dateFormat.format(new Date(selectedDueDate[0])));
            } else {
                btnDueDate.setText(R.string.label_due_date_optional);
            }
        };
        refreshDueLabel.run();

        btnDueDate.setOnClickListener(v -> {
            MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                    .setTitleText(R.string.dialog_loan_due_title)
                    .setSelection(selectedDueDate[0] > 0 ? selectedDueDate[0] : viewModel.currentTimeMillis())
                    .build();
            picker.addOnPositiveButtonClickListener(sel -> {
                if (sel != null) {
                    selectedDueDate[0] = sel;
                    refreshDueLabel.run();
                }
            });
            picker.show(getParentFragmentManager(), "LOAN_DUE_DATE_PICKER");
        });
        btnDueDate.setOnLongClickListener(v -> {
            selectedDueDate[0] = 0L;
            refreshDueLabel.run();
            return true;
        });

        btnDelete.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_delete_loan_title)
                .setMessage(getString(R.string.dialog_delete_loan_message,
                        editing.getCounterpartyName(),
                        CurrencyFormatter.formatFull(requireContext(), editing.getRemainingAmount())))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (d, w) -> {
                    viewModel.deleteLoan(editing.getId());
                    Toast.makeText(requireContext(), R.string.msg_loan_deleted, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .show());

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String person = etCounterparty.getText() != null ? etCounterparty.getText().toString().trim() : "";
            if (person.isEmpty()) {
                etCounterparty.setError(getString(R.string.error_counterparty_required));
                return;
            }
            String amtRaw = etAmount.getText() != null ? etAmount.getText().toString().replace(",", "").trim() : "";
            double amountVnd;
            try {
                if (editing != null && amtRaw.equals(prefillAmountText)) {
                    amountVnd = editing.getAmount();
                } else {
                    amountVnd = CurrencyFormatter.toVnd(requireContext(), Double.parseDouble(amtRaw));
                }
            } catch (NumberFormatException e) {
                etAmount.setError(getString(R.string.msg_invalid_amount));
                return;
            }
            if (amountVnd <= 0) {
                etAmount.setError(getString(R.string.msg_invalid_amount));
                return;
            }

            LoanModel target = editing != null ? editing : new LoanModel();
            target.setType(toggleType.getCheckedButtonId() == R.id.btn_loan_type_borrow
                    ? LoanType.BORROW
                    : LoanType.LEND);
            target.setCounterpartyName(person);
            target.setAmount(amountVnd);
            target.setWalletId(selectedWalletId[0]);
            target.setDueDateMillis(selectedDueDate[0]);
            target.setNote(etNote.getText() != null ? etNote.getText().toString().trim() : "");
            if (editing == null) {
                target.setCreatedAtMillis(viewModel.currentTimeMillis());
                target.setStatus(LoanStatus.OPEN);
                viewModel.addLoan(target);
                Toast.makeText(requireContext(), R.string.msg_loan_saved, Toast.LENGTH_SHORT).show();
            } else {
                viewModel.updateLoan(target);
                Toast.makeText(requireContext(), R.string.msg_loan_updated, Toast.LENGTH_SHORT).show();
            }
            dialog.dismiss();
        });

        dialog.show();
    }

    private void showPartialPaymentDialog(@NonNull LoanModel loan) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext(), com.google.android.material.R.style.Theme_Design_BottomSheetDialog);
        View sheet = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_loan_payment, null);
        dialog.setContentView(sheet);

        double remainingVnd = loan.getRemainingAmount();
        TextView tvInfo = sheet.findViewById(R.id.tv_payment_remaining_info);
        tvInfo.setText(getString(R.string.label_loan_remaining_info,
                CurrencyFormatter.formatFull(requireContext(), remainingVnd)));

        TextInputEditText etAmount = sheet.findViewById(R.id.et_payment_amount);
        Chip chipHalf = sheet.findViewById(R.id.chip_pay_half);
        Chip chipFull = sheet.findViewById(R.id.chip_pay_full);
        MaterialButton btnCancel = sheet.findViewById(R.id.btn_payment_cancel);
        MaterialButton btnConfirm = sheet.findViewById(R.id.btn_payment_confirm);

        chipHalf.setOnClickListener(v -> etAmount.setText(CurrencyFormatter.formatInput(requireContext(), remainingVnd * 0.5)));
        chipFull.setOnClickListener(v -> etAmount.setText(CurrencyFormatter.formatInput(requireContext(), remainingVnd)));

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnConfirm.setOnClickListener(v -> {
            String raw = etAmount.getText() != null ? etAmount.getText().toString().replace(",", "").trim() : "";
            double deltaVnd;
            try {
                deltaVnd = CurrencyFormatter.toVnd(requireContext(), Double.parseDouble(raw));
            } catch (NumberFormatException e) {
                etAmount.setError(getString(R.string.msg_invalid_amount));
                return;
            }
            if (deltaVnd <= 0) {
                etAmount.setError(getString(R.string.msg_invalid_amount));
                return;
            }
            if (deltaVnd > remainingVnd + 1.0) {
                etAmount.setError(getString(R.string.error_payment_exceeds_remaining,
                        CurrencyFormatter.formatFull(requireContext(), remainingVnd)));
                return;
            }
            Result<Void> res = viewModel.recordPayment(loan.getId(), deltaVnd);
            if (res != null && res.isSuccess()) {
                Toast.makeText(requireContext(), R.string.msg_loan_payment_recorded, Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            }
        });

        dialog.show();
    }

    private void showReminderDialog(@NonNull LoanModel loan) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext(), com.google.android.material.R.style.Theme_Design_BottomSheetDialog);
        View sheet = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_loan_reminder, null);
        dialog.setContentView(sheet);

        TextView tvSubtitle = sheet.findViewById(R.id.tv_reminder_subtitle);
        tvSubtitle.setText(getString(R.string.dialog_loan_reminder_subtitle, loan.getCounterpartyName()));

        ChipGroup toneGroup = sheet.findViewById(R.id.chip_group_reminder_tones);
        Chip chipGenZ = sheet.findViewById(R.id.chip_tone_genz);
        Chip chipSavage = sheet.findViewById(R.id.chip_tone_savage);
        Chip chipFormal = sheet.findViewById(R.id.chip_tone_formal);
        TextInputEditText etMsg = sheet.findViewById(R.id.et_reminder_message);
        MaterialButton btnCopy = sheet.findViewById(R.id.btn_reminder_copy);
        MaterialButton btnShare = sheet.findViewById(R.id.btn_reminder_share);

        String symbol = CurrencyFormatter.getSymbol(requireContext());
        double rate = CurrencyFormatter.vndPerUnit(requireContext(), symbol);
        PiggyTone initialTone = viewModel.getPreferredTone();

        if (initialTone == PiggyTone.SAVAGE_ROAST) {
            chipSavage.setChecked(true);
        } else if (initialTone == PiggyTone.FORMAL) {
            chipFormal.setChecked(true);
        } else {
            chipGenZ.setChecked(true);
        }
        etMsg.setText(viewModel.buildReminderText(initialTone, loan, symbol, rate));

        toneGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            PiggyTone selected = PiggyTone.GENZ_PLAYFUL;
            if (checkedIds.contains(R.id.chip_tone_savage)) {
                selected = PiggyTone.SAVAGE_ROAST;
            } else if (checkedIds.contains(R.id.chip_tone_formal)) {
                selected = PiggyTone.FORMAL;
            }
            etMsg.setText(viewModel.buildReminderText(selected, loan, symbol, rate));
        });

        btnCopy.setOnClickListener(v -> {
            String text = etMsg.getText() != null ? etMsg.getText().toString().trim() : "";
            ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && !text.isEmpty()) {
                cm.setPrimaryClip(ClipData.newPlainText("cosmic_signal", text));
            }
            viewModel.recordReminderSent(loan.getId());
            Toast.makeText(requireContext(), R.string.msg_reminder_copied, Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        btnShare.setOnClickListener(v -> {
            String text = etMsg.getText() != null ? etMsg.getText().toString().trim() : "";
            viewModel.recordReminderSent(loan.getId());
            Intent sendIntent = new Intent(Intent.ACTION_SEND);
            sendIntent.setType("text/plain");
            sendIntent.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(sendIntent, getString(R.string.chooser_share_reminder)));
            dialog.dismiss();
        });

        dialog.show();
    }
}
