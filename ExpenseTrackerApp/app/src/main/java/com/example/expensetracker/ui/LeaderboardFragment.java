package com.example.expensetracker.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.expensetracker.ExpenseTrackerApplication;
import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
import com.example.expensetracker.core.domain.usecase.SearchFriendUseCase;
import com.example.expensetracker.core.network.sync.FriendshipRepositoryImpl;
import com.example.expensetracker.ui.adapter.FriendRequestAdapter;
import com.example.expensetracker.ui.adapter.LeaderboardAdapter;
import com.example.expensetracker.viewmodel.GamificationViewModel;
import com.example.expensetracker.viewmodel.GamificationViewModel.FriendActionEvent;
import com.example.expensetracker.viewmodel.GamificationViewModel.LeaderboardEntry;
import com.example.expensetracker.viewmodel.GamificationViewModel.PiggyUiState;
import com.example.expensetracker.viewmodel.GamificationViewModel.RankingMetric;
import com.example.expensetracker.viewmodel.GamificationViewModel.RankingScope;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;
import java.util.Locale;

import javax.inject.Inject;

/**
 * Saving Leaderboard & Two-Way Friends tab inside DashboardFragment.
 */
public class LeaderboardFragment extends Fragment {

    @Inject
    ViewModelProvider.Factory viewModelFactory;

    private GamificationViewModel viewModel;
    private LeaderboardAdapter leaderboardAdapter;
    private FriendRequestAdapter incomingAdapter;
    private FriendRequestAdapter outgoingAdapter;

    private TextView tvUserRankSummary;
    private TextView tvUserStageSummary;
    private TextView tvUserStreakSummary;
    private TextView tvUserTotalDaysSummary;
    private View cardGuestEmpty;
    private View llSignedInContent;
    private MaterialButton btnMetricStreak;
    private MaterialButton btnMetricTotalDays;
    private ChipGroup chipGroupScope;
    private View cardRequests;
    private TextView tvIncomingHeader;
    private RecyclerView rvIncomingRequests;
    private TextView tvOutgoingHeader;
    private RecyclerView rvOutgoingRequests;
    private ProgressBar pbLoading;
    private View cardError;
    private View cardFriendsEmpty;
    private RecyclerView rvLeaderboard;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_leaderboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ((ExpenseTrackerApplication) requireActivity().getApplication()).getAppComponent().inject(this);
        viewModel = new ViewModelProvider(requireActivity(), viewModelFactory).get(GamificationViewModel.class);

        bindViews(view);
        setupRecyclerViews(view);
        setupInteractions(view);
        observeViewModel();

        requireActivity().getSupportFragmentManager().setFragmentResultListener(
                AuthFragment.RESULT_AUTH_CHANGED, getViewLifecycleOwner(),
                (key, result) -> {
                    viewModel.refreshUserIdentity();
                    viewModel.syncLeaderboardWithCloud();
                });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refreshUserIdentity();
            viewModel.syncLeaderboardWithCloud();
        }
    }

    private void bindViews(@NonNull View view) {
        tvUserRankSummary = view.findViewById(R.id.tv_user_rank_summary);
        tvUserStageSummary = view.findViewById(R.id.tv_user_stage_summary);
        tvUserStreakSummary = view.findViewById(R.id.tv_user_streak_summary);
        tvUserTotalDaysSummary = view.findViewById(R.id.tv_user_total_days_summary);
        cardGuestEmpty = view.findViewById(R.id.card_leaderboard_guest_empty);
        llSignedInContent = view.findViewById(R.id.ll_leaderboard_signed_in_content);
        btnMetricStreak = view.findViewById(R.id.btn_metric_streak);
        btnMetricTotalDays = view.findViewById(R.id.btn_metric_total_days);
        chipGroupScope = view.findViewById(R.id.chip_group_scope);
        cardRequests = view.findViewById(R.id.card_friend_requests);
        tvIncomingHeader = view.findViewById(R.id.tv_incoming_header);
        rvIncomingRequests = view.findViewById(R.id.rv_incoming_requests);
        tvOutgoingHeader = view.findViewById(R.id.tv_outgoing_header);
        rvOutgoingRequests = view.findViewById(R.id.rv_outgoing_requests);
        pbLoading = view.findViewById(R.id.pb_leaderboard_loading);
        cardError = view.findViewById(R.id.card_leaderboard_error);
        cardFriendsEmpty = view.findViewById(R.id.card_friends_empty);
        rvLeaderboard = view.findViewById(R.id.rv_leaderboard);
    }

    private void setupRecyclerViews(@NonNull View view) {
        rvLeaderboard.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvLeaderboard.setNestedScrollingEnabled(false);
        leaderboardAdapter = new LeaderboardAdapter();
        leaderboardAdapter.setActionListener(new LeaderboardAdapter.OnLeaderboardActionListener() {
            @Override
            public void onSendRequest(@NonNull LeaderboardEntry entry) {
                viewModel.sendFriendRequest(entry.userId, displayOrHandle(entry.displayName, entry.username));
            }

            @Override
            public void onAcceptRequest(@NonNull LeaderboardEntry entry) {
                if (entry.friendshipId != null) {
                    viewModel.respondFriendRequest(entry.friendshipId, true, displayOrHandle(entry.displayName, entry.username));
                }
            }

            @Override
            public void onCancelOutgoing(@NonNull LeaderboardEntry entry) {
                if (entry.friendshipId != null) {
                    confirmCancelRequest(entry.friendshipId, displayOrHandle(entry.displayName, entry.username));
                }
            }

            @Override
            public void onUnfriend(@NonNull LeaderboardEntry entry) {
                if (entry.friendshipId != null) {
                    confirmUnfriend(entry.friendshipId, displayOrHandle(entry.displayName, entry.username));
                }
            }
        });
        rvLeaderboard.setAdapter(leaderboardAdapter);

        FriendRequestAdapter.OnRequestActionListener reqListener = new FriendRequestAdapter.OnRequestActionListener() {
            @Override
            public void onAccept(@NonNull FriendshipModel item) {
                if (item.getFriendshipId() != null) {
                    viewModel.respondFriendRequest(
                            item.getFriendshipId(),
                            true,
                            displayOrHandle(item.getDisplayName(), item.getUsername())
                    );
                }
            }

            @Override
            public void onDeclineOrCancel(@NonNull FriendshipModel item, boolean isOutgoing) {
                if (item.getFriendshipId() == null) {
                    return;
                }
                String label = displayOrHandle(item.getDisplayName(), item.getUsername());
                if (isOutgoing) {
                    confirmCancelRequest(item.getFriendshipId(), label);
                } else {
                    viewModel.respondFriendRequest(item.getFriendshipId(), false, label);
                }
            }
        };

        incomingAdapter = new FriendRequestAdapter(reqListener);
        rvIncomingRequests.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvIncomingRequests.setNestedScrollingEnabled(false);
        rvIncomingRequests.setAdapter(incomingAdapter);

        outgoingAdapter = new FriendRequestAdapter(reqListener);
        rvOutgoingRequests.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvOutgoingRequests.setNestedScrollingEnabled(false);
        rvOutgoingRequests.setAdapter(outgoingAdapter);
    }

    private void setupInteractions(@NonNull View view) {
        View btnSignIn = view.findViewById(R.id.btn_leaderboard_sign_in);
        if (btnSignIn != null) {
            btnSignIn.setOnClickListener(v ->
                    new AuthFragment().show(requireActivity().getSupportFragmentManager(), AuthFragment.TAG));
        }

        View btnRetry = view.findViewById(R.id.btn_leaderboard_retry);
        if (btnRetry != null) {
            btnRetry.setOnClickListener(v -> viewModel.syncLeaderboardWithCloud());
        }

        btnMetricStreak.setOnClickListener(v -> {
            btnMetricStreak.setChecked(true);
            btnMetricTotalDays.setChecked(false);
            viewModel.setRankingMetric(RankingMetric.STREAK);
        });

        btnMetricTotalDays.setOnClickListener(v -> {
            btnMetricStreak.setChecked(false);
            btnMetricTotalDays.setChecked(true);
            viewModel.setRankingMetric(RankingMetric.TOTAL_SAFE_DAYS);
        });

        chipGroupScope.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip_scope_friends)) {
                viewModel.setRankingScope(RankingScope.FRIENDS);
            } else if (checkedIds.contains(R.id.chip_scope_global)) {
                viewModel.setRankingScope(RankingScope.GLOBAL);
            }
        });

        View btnAddFriend = view.findViewById(R.id.btn_add_friend);
        if (btnAddFriend != null) {
            btnAddFriend.setOnClickListener(v -> showSearchFriendDialog());
        }
    }

    private void showSearchFriendDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_search_friend, null);
        TextInputEditText etUsername = dialogView.findViewById(R.id.et_search_username);
        MaterialButton btnSearch = dialogView.findViewById(R.id.btn_search_user);
        ProgressBar pbSearch = dialogView.findViewById(R.id.pb_search_friend);
        TextView tvError = dialogView.findViewById(R.id.tv_search_friend_error);
        View cardResult = dialogView.findViewById(R.id.card_search_result);
        TextView tvResInitial = dialogView.findViewById(R.id.tv_search_res_initial);
        TextView tvResName = dialogView.findViewById(R.id.tv_search_res_name);
        TextView tvResMeta = dialogView.findViewById(R.id.tv_search_res_meta);
        MaterialButton btnSendReq = dialogView.findViewById(R.id.btn_search_send_request);

        viewModel.clearFriendSearchResult();

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_add_friend_title)
                .setView(dialogView)
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        Runnable triggerSearch = () -> {
            String query = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
            viewModel.searchFriendByUsername(query);
        };
        btnSearch.setOnClickListener(v -> triggerSearch.run());
        etUsername.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                triggerSearch.run();
                return true;
            }
            return false;
        });

        Observer<Result<LeaderboardProfileModel>> searchObserver = result -> {
            if (result == null) {
                pbSearch.setVisibility(View.GONE);
                tvError.setVisibility(View.GONE);
                cardResult.setVisibility(View.GONE);
                return;
            }
            if (result.isLoading()) {
                pbSearch.setVisibility(View.VISIBLE);
                tvError.setVisibility(View.GONE);
                cardResult.setVisibility(View.GONE);
                btnSearch.setEnabled(false);
                return;
            }
            pbSearch.setVisibility(View.GONE);
            btnSearch.setEnabled(true);

            if (!result.isSuccess() || result.getData() == null) {
                cardResult.setVisibility(View.GONE);
                tvError.setVisibility(View.VISIBLE);
                tvError.setText(mapFriendErrorMessage(result.getMessage()));
                return;
            }

            tvError.setVisibility(View.GONE);
            cardResult.setVisibility(View.VISIBLE);
            LeaderboardProfileModel profile = result.getData();
            String label = displayOrHandle(profile.getDisplayName(), profile.getUsername());
            tvResInitial.setText(initialOf(label));
            tvResName.setText(label);
            tvResMeta.setText(profile.getUsername() + " · "
                    + getString(R.string.leaderboard_score_days, profile.getStreakDays()));

            FriendshipModel existing = viewModel.findFriendshipByUserId(profile.getUserId());
            if (existing != null && existing.getStatus() == FriendshipStatus.ACCEPTED) {
                btnSendReq.setText(R.string.friend_status_friends);
                btnSendReq.setEnabled(false);
                btnSendReq.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.card_dark));
                btnSendReq.setOnClickListener(null);
            } else if (existing != null && existing.getStatus() == FriendshipStatus.PENDING_OUTGOING) {
                btnSendReq.setText(R.string.friend_status_sent);
                btnSendReq.setEnabled(false);
                btnSendReq.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.card_dark));
                btnSendReq.setOnClickListener(null);
            } else if (existing != null && existing.getStatus() == FriendshipStatus.PENDING_INCOMING) {
                btnSendReq.setText(R.string.action_accept);
                btnSendReq.setEnabled(true);
                btnSendReq.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.income_green));
                btnSendReq.setOnClickListener(v -> {
                    viewModel.respondFriendRequest(existing.getFriendshipId(), true, label);
                    dialog.dismiss();
                });
            } else {
                btnSendReq.setText(R.string.action_send_request);
                btnSendReq.setEnabled(true);
                btnSendReq.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.expense_orange));
                btnSendReq.setOnClickListener(v -> {
                    viewModel.sendFriendRequest(profile.getUserId(), label);
                    dialog.dismiss();
                });
            }
        };

        viewModel.getFriendSearchResult().observe(getViewLifecycleOwner(), searchObserver);
        dialog.setOnDismissListener(d -> {
            viewModel.getFriendSearchResult().removeObserver(searchObserver);
            viewModel.clearFriendSearchResult();
        });
        dialog.show();
    }

    private void confirmUnfriend(@NonNull String friendshipId, @NonNull String label) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.dialog_unfriend_title, label))
                .setMessage(getString(R.string.dialog_unfriend_message, label))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_unfriend, (d, w) ->
                        viewModel.cancelOrRemoveFriend(friendshipId, false, label))
                .show();
    }

    private void confirmCancelRequest(@NonNull String friendshipId, @NonNull String label) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_cancel_request_title)
                .setMessage(getString(R.string.dialog_cancel_request_message, label))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_cancel_request, (d, w) ->
                        viewModel.cancelOrRemoveFriend(friendshipId, true, label))
                .show();
    }

    private void observeViewModel() {
        viewModel.getPiggyState().observe(getViewLifecycleOwner(), this::renderUserStandingSummary);

        viewModel.getIsSignedIn().observe(getViewLifecycleOwner(), signedIn -> {
            boolean loggedIn = Boolean.TRUE.equals(signedIn);
            cardGuestEmpty.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
            llSignedInContent.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
            if (!loggedIn) {
                tvUserRankSummary.setText(R.string.leaderboard_rank_unranked);
            }
        });

        viewModel.getLeaderboardEntries().observe(getViewLifecycleOwner(), entries -> {
            RankingMetric metric = viewModel.getCurrentMetric().getValue();
            boolean isFriendsTab = viewModel.getCurrentScope().getValue() == RankingScope.FRIENDS;
            leaderboardAdapter.submitData(entries, metric, isFriendsTab);
            updateRankSummary(entries);
            renderContentStates();
        });

        viewModel.getCurrentMetric().observe(getViewLifecycleOwner(), metric -> {
            boolean isStreak = metric == RankingMetric.STREAK;
            btnMetricStreak.setChecked(isStreak);
            btnMetricTotalDays.setChecked(!isStreak);
            boolean isFriendsTab = viewModel.getCurrentScope().getValue() == RankingScope.FRIENDS;
            leaderboardAdapter.submitData(viewModel.getLeaderboardEntries().getValue(), metric, isFriendsTab);
        });

        viewModel.getCurrentScope().observe(getViewLifecycleOwner(), scope -> {
            if (scope == RankingScope.FRIENDS) {
                chipGroupScope.check(R.id.chip_scope_friends);
            } else {
                chipGroupScope.check(R.id.chip_scope_global);
            }
            leaderboardAdapter.submitData(
                    viewModel.getLeaderboardEntries().getValue(),
                    viewModel.getCurrentMetric().getValue(),
                    scope == RankingScope.FRIENDS
            );
            renderContentStates();
        });

        viewModel.getIncomingRequests().observe(getViewLifecycleOwner(), list -> {
            incomingAdapter.submitList(list);
            renderRequestsCard();
        });

        viewModel.getOutgoingRequests().observe(getViewLifecycleOwner(), list -> {
            outgoingAdapter.submitList(list);
            renderRequestsCard();
        });

        viewModel.getIsLeaderboardLoading().observe(getViewLifecycleOwner(), loading -> renderContentStates());
        viewModel.getLeaderboardError().observe(getViewLifecycleOwner(), err -> renderContentStates());

        viewModel.getFriendActionEvent().observe(getViewLifecycleOwner(), event -> {
            if (event == null) {
                return;
            }
            String message;
            switch (event.type) {
                case REQUEST_SENT:
                    message = getString(R.string.msg_friend_request_sent, safeLabel(event.targetLabel));
                    break;
                case REQUEST_ACCEPTED:
                    message = getString(R.string.msg_friend_request_accepted, safeLabel(event.targetLabel));
                    break;
                case REQUEST_DECLINED:
                    message = getString(R.string.msg_friend_request_declined, safeLabel(event.targetLabel));
                    break;
                case REQUEST_CANCELLED:
                    message = getString(R.string.msg_friend_request_cancelled, safeLabel(event.targetLabel));
                    break;
                case UNFRIENDED:
                    message = getString(R.string.msg_friend_removed, safeLabel(event.targetLabel));
                    break;
                case ERROR:
                default:
                    message = mapFriendErrorMessage(event.errorCode);
                    break;
            }
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            viewModel.clearFriendActionEvent();
        });
    }

    private void renderRequestsCard() {
        List<FriendshipModel> incoming = viewModel.getIncomingRequests().getValue();
        List<FriendshipModel> outgoing = viewModel.getOutgoingRequests().getValue();
        boolean hasIncoming = incoming != null && !incoming.isEmpty();
        boolean hasOutgoing = outgoing != null && !outgoing.isEmpty();

        cardRequests.setVisibility((hasIncoming || hasOutgoing) ? View.VISIBLE : View.GONE);
        tvIncomingHeader.setVisibility(hasIncoming ? View.VISIBLE : View.GONE);
        rvIncomingRequests.setVisibility(hasIncoming ? View.VISIBLE : View.GONE);
        tvOutgoingHeader.setVisibility(hasOutgoing ? View.VISIBLE : View.GONE);
        rvOutgoingRequests.setVisibility(hasOutgoing ? View.VISIBLE : View.GONE);
    }

    private void renderContentStates() {
        boolean isSignedIn = Boolean.TRUE.equals(viewModel.getIsSignedIn().getValue());
        if (!isSignedIn) {
            pbLoading.setVisibility(View.GONE);
            cardError.setVisibility(View.GONE);
            cardFriendsEmpty.setVisibility(View.GONE);
            rvLeaderboard.setVisibility(View.GONE);
            return;
        }

        boolean loading = Boolean.TRUE.equals(viewModel.getIsLeaderboardLoading().getValue());
        String error = viewModel.getLeaderboardError().getValue();
        boolean isFriendsTab = viewModel.getCurrentScope().getValue() == RankingScope.FRIENDS;
        List<LeaderboardEntry> entries = viewModel.getLeaderboardEntries().getValue();
        boolean empty = entries == null || entries.isEmpty();

        pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        cardError.setVisibility(!loading && error != null ? View.VISIBLE : View.GONE);
        cardFriendsEmpty.setVisibility(!loading && isFriendsTab && empty && error == null ? View.VISIBLE : View.GONE);
        rvLeaderboard.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void renderUserStandingSummary(@Nullable PiggyUiState state) {
        if (state == null) {
            return;
        }
        tvUserStageSummary.setText(LeaderboardAdapter.stageLabel(requireContext(), state.stage));
        tvUserStreakSummary.setText(getString(R.string.piggy_streak_badge, state.streakDays));
        tvUserTotalDaysSummary.setText(getString(R.string.piggy_total_days_badge, state.totalSafeDays));
    }

    private void updateRankSummary(@Nullable List<LeaderboardEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            tvUserRankSummary.setText(R.string.leaderboard_rank_unranked);
            return;
        }
        for (LeaderboardEntry entry : entries) {
            if (entry.isCurrentUser) {
                tvUserRankSummary.setText(getString(R.string.leaderboard_your_rank_format, entry.rank));
                return;
            }
        }
        tvUserRankSummary.setText(R.string.leaderboard_rank_unranked);
    }

    private String mapFriendErrorMessage(@Nullable String code) {
        if (SearchFriendUseCase.ERR_NOT_SIGNED_IN.equals(code)) {
            return getString(R.string.error_friend_not_signed_in);
        }
        if (SearchFriendUseCase.ERR_INVALID_USERNAME.equals(code)) {
            return getString(R.string.error_friend_invalid_username);
        }
        if (SearchFriendUseCase.ERR_CANNOT_ADD_SELF.equals(code)) {
            return getString(R.string.error_friend_cannot_add_self);
        }
        if (SearchFriendUseCase.ERR_USER_NOT_FOUND.equals(code)) {
            return getString(R.string.error_friend_not_found);
        }
        if (FriendshipRepositoryImpl.ERR_ALREADY_EXISTS.equals(code)) {
            return getString(R.string.error_friend_already_exists);
        }
        return getString(R.string.error_friend_network);
    }

    private static String displayOrHandle(@Nullable String displayName, @Nullable String username) {
        if (displayName != null && !displayName.trim().isEmpty()) {
            return displayName.trim();
        }
        return username != null ? username.trim() : "";
    }

    private static String safeLabel(@Nullable String label) {
        return label != null ? label : "";
    }

    private static String initialOf(@Nullable String name) {
        if (name == null || name.trim().isEmpty()) {
            return "?";
        }
        String trimmed = name.trim();
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }
}
