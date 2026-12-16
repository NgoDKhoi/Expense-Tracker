package com.example.expensetracker.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adapter rendering incoming or outgoing pending friend requests.
 */
public class FriendRequestAdapter extends RecyclerView.Adapter<FriendRequestAdapter.ViewHolder> {

    public interface OnRequestActionListener {
        void onAccept(@NonNull FriendshipModel item);

        void onDeclineOrCancel(@NonNull FriendshipModel item, boolean isOutgoing);
    }

    private final List<FriendshipModel> items = new ArrayList<>();
    private final OnRequestActionListener listener;

    public FriendRequestAdapter(@NonNull OnRequestActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<FriendshipModel> list) {
        items.clear();
        if (list != null) {
            items.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_friend_request, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        FriendshipModel item = items.get(position);
        Context context = holder.itemView.getContext();
        String name = item.getDisplayName() != null && !item.getDisplayName().trim().isEmpty()
                ? item.getDisplayName()
                : item.getUsername();

        holder.tvInitial.setText(initialOf(name));
        holder.tvName.setText(name);
        holder.tvMeta.setText(item.getUsername() + " · "
                + context.getString(R.string.leaderboard_score_days, item.getStreakDays()));

        boolean isOutgoing = item.getStatus() == FriendshipStatus.PENDING_OUTGOING;
        holder.btnAccept.setVisibility(isOutgoing ? View.GONE : View.VISIBLE);
        holder.btnSecondary.setText(isOutgoing ? R.string.action_cancel_request : R.string.action_decline);

        holder.btnAccept.setOnClickListener(v -> listener.onAccept(item));
        holder.btnSecondary.setOnClickListener(v -> listener.onDeclineOrCancel(item, isOutgoing));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private static String initialOf(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "?";
        }
        String trimmed = name.trim();
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvInitial;
        final TextView tvName;
        final TextView tvMeta;
        final MaterialButton btnAccept;
        final MaterialButton btnSecondary;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvInitial = itemView.findViewById(R.id.tv_req_initial);
            tvName = itemView.findViewById(R.id.tv_req_name);
            tvMeta = itemView.findViewById(R.id.tv_req_meta);
            btnAccept = itemView.findViewById(R.id.btn_req_accept);
            btnSecondary = itemView.findViewById(R.id.btn_req_secondary);
        }
    }
}
