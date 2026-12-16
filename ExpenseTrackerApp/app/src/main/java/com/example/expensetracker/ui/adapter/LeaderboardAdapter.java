package com.example.expensetracker.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.example.expensetracker.viewmodel.GamificationViewModel.EvolutionStage;
import com.example.expensetracker.viewmodel.GamificationViewModel.LeaderboardEntry;
import com.example.expensetracker.viewmodel.GamificationViewModel.RankingMetric;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adapter rendering the Piggy Saver Leaderboard rows with real friendship state actions.
 */
public class LeaderboardAdapter extends RecyclerView.Adapter<LeaderboardAdapter.ViewHolder> {

    public interface OnLeaderboardActionListener {
        void onSendRequest(@NonNull LeaderboardEntry entry);

        void onAcceptRequest(@NonNull LeaderboardEntry entry);

        void onCancelOutgoing(@NonNull LeaderboardEntry entry);

        void onUnfriend(@NonNull LeaderboardEntry entry);
    }

    private final List<LeaderboardEntry> entries = new ArrayList<>();
    private RankingMetric metric = RankingMetric.STREAK;
    private boolean showUnfriendOnFriendsTab = false;
    @Nullable
    private OnLeaderboardActionListener listener;

    public void setActionListener(@Nullable OnLeaderboardActionListener listener) {
        this.listener = listener;
    }

    public void submitData(List<LeaderboardEntry> items, RankingMetric currentMetric) {
        submitData(items, currentMetric, false);
    }

    public void submitData(List<LeaderboardEntry> items,
                           RankingMetric currentMetric,
                           boolean isFriendsTab) {
        entries.clear();
        if (items != null) {
            entries.addAll(items);
        }
        if (currentMetric != null) {
            metric = currentMetric;
        }
        this.showUnfriendOnFriendsTab = isFriendsTab;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_leaderboard, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        LeaderboardEntry item = entries.get(position);
        Context context = holder.itemView.getContext();

        holder.itemView.setBackgroundResource(item.isCurrentUser
                ? R.drawable.bg_leaderboard_current_user
                : R.drawable.bg_leaderboard_item);

        holder.tvRank.setText(formatRank(item.rank));
        holder.tvInitial.setText(initialOf(item.displayName));

        String nameText = item.isCurrentUser
                ? item.displayName + context.getString(R.string.leaderboard_you_suffix)
                : item.displayName;
        holder.tvName.setText(nameText);

        holder.tvLevel.setText(stageLabel(context, item.stage) + " · " + item.username);

        int score = metric == RankingMetric.STREAK ? item.streakDays : item.totalSafeDays;
        holder.tvScore.setText(context.getString(R.string.leaderboard_score_days, score));

        bindActionButton(holder.btnAction, item, context);
    }

    private void bindActionButton(MaterialButton btn, LeaderboardEntry item, Context context) {
        if (item.isCurrentUser || item.userId == null || item.userId.trim().isEmpty()) {
            btn.setVisibility(View.GONE);
            btn.setOnClickListener(null);
            return;
        }
        btn.setVisibility(View.VISIBLE);
        btn.setEnabled(true);

        FriendshipStatus status = item.friendshipStatus;
        if (status == FriendshipStatus.ACCEPTED) {
            if (showUnfriendOnFriendsTab) {
                btn.setText(R.string.action_unfriend);
                btn.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
                btn.setContentDescription(context.getString(R.string.cd_unfriend_row));
                btn.setOnClickListener(v -> {
                    if (listener != null) {
                        listener.onUnfriend(item);
                    }
                });
            } else {
                btn.setText(R.string.friend_status_friends);
                btn.setTextColor(ContextCompat.getColor(context, R.color.income_green));
                btn.setEnabled(false);
                btn.setOnClickListener(null);
            }
            return;
        }

        if (status == FriendshipStatus.PENDING_OUTGOING) {
            btn.setText(R.string.friend_status_sent);
            btn.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
            btn.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onCancelOutgoing(item);
                }
            });
            return;
        }

        if (status == FriendshipStatus.PENDING_INCOMING) {
            btn.setText(R.string.action_accept);
            btn.setTextColor(ContextCompat.getColor(context, R.color.income_green));
            btn.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onAcceptRequest(item);
                }
            });
            return;
        }

        // Not connected yet on Global leaderboard
        btn.setText("+");
        btn.setTextColor(ContextCompat.getColor(context, R.color.expense_orange));
        btn.setContentDescription(context.getString(R.string.cd_add_friend_row));
        btn.setOnClickListener(v -> {
            if (listener != null) {
                listener.onSendRequest(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    private static String formatRank(int rank) {
        switch (rank) {
            case 1:
                return "🥇";
            case 2:
                return "🥈";
            case 3:
                return "🥉";
            default:
                return "#" + rank;
        }
    }

    private static String initialOf(String displayName) {
        if (displayName == null || displayName.trim().isEmpty()) {
            return "?";
        }
        String trimmed = displayName.trim();
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }

    public static String stageLabel(Context context, EvolutionStage stage) {
        if (stage == null) {
            return context.getString(R.string.piggy_level_baby);
        }
        switch (stage) {
            case STUDENT:
                return context.getString(R.string.piggy_level_student);
            case ADULT:
                return context.getString(R.string.piggy_level_adult);
            case ROYAL:
                return context.getString(R.string.piggy_level_royal);
            case BABY:
            default:
                return context.getString(R.string.piggy_level_baby);
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvRank;
        final TextView tvInitial;
        final TextView tvName;
        final TextView tvLevel;
        final TextView tvScore;
        final MaterialButton btnAction;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvRank = itemView.findViewById(R.id.tv_rank);
            tvInitial = itemView.findViewById(R.id.tv_user_initial);
            tvName = itemView.findViewById(R.id.tv_user_name);
            tvLevel = itemView.findViewById(R.id.tv_user_piggy_level);
            tvScore = itemView.findViewById(R.id.tv_user_score);
            btnAction = itemView.findViewById(R.id.btn_row_friend_action);
        }
    }
}
