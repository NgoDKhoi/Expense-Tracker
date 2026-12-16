package com.example.expensetracker.ui.adapter;

import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.model.LoanDisplayState;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.util.CurrencyFormatter;
import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Adapter rendering Lend & Borrow cards with GenZ state badges, progress, and quick actions. */
public class LoanAdapter extends RecyclerView.Adapter<LoanAdapter.LoanViewHolder> {

    public interface Listener {
        void onItemClick(LoanModel loan);
        void onRemindClick(LoanModel loan);
        void onPartialPayClick(LoanModel loan);
        void onSettleClick(LoanModel loan);
    }

    private final Listener listener;
    private final List<LoanModel> items = new ArrayList<>();
    private final Map<Long, String> walletNames = new HashMap<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
    private long nowMillis = System.currentTimeMillis();

    public LoanAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<LoanModel> loans, Map<Long, String> wallets, long nowMillis) {
        items.clear();
        if (loans != null) {
            items.addAll(loans);
        }
        walletNames.clear();
        if (wallets != null) {
            walletNames.putAll(wallets);
        }
        this.nowMillis = nowMillis;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public LoanViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_loan, parent, false);
        return new LoanViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LoanViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class LoanViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvBadge;
        private final TextView tvWallet;
        private final ImageView ivThumb;
        private final TextView tvCounterparty;
        private final TextView tvNote;
        private final TextView tvAmount;
        private final ProgressBar pbProgress;
        private final TextView tvMeta;
        private final View llActions;
        private final MaterialButton btnRemind;
        private final MaterialButton btnPartialPay;
        private final MaterialButton btnSettle;

        LoanViewHolder(@NonNull View itemView) {
            super(itemView);
            tvBadge = itemView.findViewById(R.id.tv_loan_state_badge);
            tvWallet = itemView.findViewById(R.id.tv_loan_wallet);
            ivThumb = itemView.findViewById(R.id.iv_loan_thumb);
            tvCounterparty = itemView.findViewById(R.id.tv_loan_counterparty);
            tvNote = itemView.findViewById(R.id.tv_loan_note);
            tvAmount = itemView.findViewById(R.id.tv_loan_amount);
            pbProgress = itemView.findViewById(R.id.pb_loan_progress);
            tvMeta = itemView.findViewById(R.id.tv_loan_meta);
            llActions = itemView.findViewById(R.id.ll_loan_actions);
            btnRemind = itemView.findViewById(R.id.btn_loan_remind);
            btnPartialPay = itemView.findViewById(R.id.btn_loan_partial_pay);
            btnSettle = itemView.findViewById(R.id.btn_loan_settle);
        }

        void bind(LoanModel loan) {
            Context ctx = itemView.getContext();
            LoanDisplayState state = loan.resolveDisplayState(nowMillis);
            applyStateBadge(ctx, state, loan);

            String walletName = walletNames.get(loan.getWalletId());
            if (walletName != null && !walletName.isEmpty()) {
                tvWallet.setVisibility(View.VISIBLE);
                tvWallet.setText(walletName);
            } else {
                tvWallet.setVisibility(View.GONE);
            }

            if (loan.getImageUri() != null && !loan.getImageUri().trim().isEmpty()) {
                ivThumb.setVisibility(View.VISIBLE);
                ivThumb.setImageURI(Uri.parse(loan.getImageUri()));
            } else {
                ivThumb.setVisibility(View.GONE);
            }

            tvCounterparty.setText(loan.getCounterpartyName());
            if (loan.getNote() != null && !loan.getNote().trim().isEmpty()) {
                tvNote.setVisibility(View.VISIBLE);
                tvNote.setText(loan.getNote().trim());
            } else {
                tvNote.setVisibility(View.GONE);
            }

            boolean isSettled = loan.getStatus() == LoanStatus.SETTLED;
            double displayVnd = isSettled ? loan.getAmount() : loan.getRemainingAmount();
            tvAmount.setText(CurrencyFormatter.formatFull(ctx, displayVnd));

            if (!isSettled && loan.getPaidAmount() > 0 && loan.getAmount() > 0) {
                int pct = (int) Math.min(100, Math.round((loan.getPaidAmount() / loan.getAmount()) * 100.0));
                pbProgress.setVisibility(View.VISIBLE);
                pbProgress.setProgress(pct);
            } else {
                pbProgress.setVisibility(View.GONE);
            }

            tvMeta.setText(buildMetaLine(ctx, loan));

            if (isSettled) {
                llActions.setVisibility(View.GONE);
            } else {
                llActions.setVisibility(View.VISIBLE);
                boolean isLend = loan.getType() == LoanType.LEND;
                btnRemind.setVisibility(isLend ? View.VISIBLE : View.GONE);
                btnSettle.setText(isLend ? R.string.loan_action_landed : R.string.loan_action_returned);

                btnRemind.setOnClickListener(v -> listener.onRemindClick(loan));
                btnPartialPay.setOnClickListener(v -> listener.onPartialPayClick(loan));
                btnSettle.setOnClickListener(v -> listener.onSettleClick(loan));
            }

            itemView.setOnClickListener(v -> listener.onItemClick(loan));
        }

        private void applyStateBadge(Context ctx, LoanDisplayState state, LoanModel loan) {
            switch (state) {
                case DRIFTING:
                    tvBadge.setText(ctx.getString(R.string.loan_state_drifting, loan.getOverdueDays(nowMillis)));
                    tvBadge.setTextColor(Color.parseColor("#FF5252"));
                    break;
                case LANDED:
                    tvBadge.setText(R.string.loan_state_landed);
                    tvBadge.setTextColor(Color.parseColor("#4CAF50"));
                    break;
                case IN_TRANSIT:
                    tvBadge.setText(R.string.loan_state_in_transit);
                    tvBadge.setTextColor(Color.parseColor("#FFB300"));
                    break;
                case RETURNED:
                    tvBadge.setText(R.string.loan_state_returned);
                    tvBadge.setTextColor(Color.parseColor("#4CAF50"));
                    break;
                case TRAVELING:
                default:
                    tvBadge.setText(R.string.loan_state_traveling);
                    tvBadge.setTextColor(Color.parseColor("#00BCD4"));
                    break;
            }
        }

        private String buildMetaLine(Context ctx, LoanModel loan) {
            List<String> parts = new ArrayList<>();
            if (loan.getStatus() == LoanStatus.OPEN && loan.getPaidAmount() > 0) {
                parts.add(ctx.getString(R.string.loan_meta_remaining,
                        CurrencyFormatter.formatCompact(ctx, loan.getRemainingAmount()),
                        CurrencyFormatter.formatCompact(ctx, loan.getAmount())));
            }
            if (loan.getDueDateMillis() > 0) {
                int overdue = loan.getOverdueDays(nowMillis);
                if (overdue > 0) {
                    parts.add(ctx.getString(R.string.loan_meta_overdue, overdue));
                } else {
                    parts.add(ctx.getString(R.string.loan_meta_due,
                            dateFormat.format(new Date(loan.getDueDateMillis()))));
                }
            } else {
                parts.add(dateFormat.format(new Date(loan.getCreatedAtMillis() > 0
                        ? loan.getCreatedAtMillis()
                        : loan.getUpdatedAt())));
            }
            if (loan.getReminderCount() > 0) {
                parts.add(ctx.getString(R.string.loan_meta_reminded, loan.getReminderCount()));
            }
            return String.join(" • ", parts);
        }
    }
}
