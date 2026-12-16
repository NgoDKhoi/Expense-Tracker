package com.example.expensetracker.core.network.sync;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;
import com.example.expensetracker.core.domain.usecase.SearchFriendUseCase;
import com.example.expensetracker.core.network.sync.dto.CreateFriendshipRequest;
import com.example.expensetracker.core.network.sync.dto.FriendshipRow;
import com.example.expensetracker.core.network.sync.dto.LeaderboardRow;
import com.example.expensetracker.core.network.sync.dto.SearchUserRequest;
import com.example.expensetracker.core.network.sync.dto.UpdateFriendshipStatusRequest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.inject.Inject;
import javax.inject.Singleton;

import retrofit2.Response;

/**
 * Supabase PostgREST / RPC implementation of two-way friendships.
 */
@Singleton
public class FriendshipRepositoryImpl implements IFriendshipRepository {

    public static final String ERR_ALREADY_EXISTS = "ALREADY_EXISTS";
    public static final String ERR_NETWORK = "NETWORK_ERROR";

    private final SupabaseSyncApi api;
    private final IAuthRepository authRepository;

    @Inject
    public FriendshipRepositoryImpl(SupabaseSyncApi api, IAuthRepository authRepository) {
        this.api = api;
        this.authRepository = authRepository;
    }

    @Override
    public Result<LeaderboardProfileModel> searchUserByUsername(String username) {
        SessionAuth auth = requireSession();
        if (auth == null) {
            return Result.error(SearchFriendUseCase.ERR_NOT_SIGNED_IN, null);
        }
        String clean = SearchFriendUseCase.normalizeHandle(username);
        if (clean == null) {
            return Result.error(SearchFriendUseCase.ERR_INVALID_USERNAME, null);
        }
        try {
            Response<List<LeaderboardRow>> response = api.searchUserByUsername(
                    auth.bearer,
                    new SearchUserRequest(clean)
            ).execute();
            if (!response.isSuccessful()) {
                return Result.error("HTTP_" + response.code(), null);
            }
            List<LeaderboardRow> rows = response.body();
            if (rows == null || rows.isEmpty() || rows.get(0) == null) {
                return Result.error(SearchFriendUseCase.ERR_USER_NOT_FOUND, null);
            }
            LeaderboardRow row = rows.get(0);
            return Result.success(new LeaderboardProfileModel(
                    row.userId,
                    row.displayName != null ? row.displayName : formatHandle(row.username),
                    formatHandle(row.username),
                    row.streakDays,
                    row.totalSafeDays,
                    row.stage != null ? row.stage : "BABY"
            ));
        } catch (Exception e) {
            return Result.error(ERR_NETWORK, e);
        }
    }

    @Override
    public Result<List<FriendshipModel>> getMyFriendships() {
        SessionAuth auth = requireSession();
        if (auth == null) {
            return Result.error(SearchFriendUseCase.ERR_NOT_SIGNED_IN, null);
        }
        try {
            Response<List<FriendshipRow>> response = api.getMyFriendships(
                    auth.bearer,
                    Collections.emptyMap()
            ).execute();
            if (!response.isSuccessful()) {
                return Result.error("HTTP_" + response.code(), null);
            }
            List<FriendshipRow> rows = response.body();
            if (rows == null || rows.isEmpty()) {
                return Result.success(Collections.emptyList());
            }
            List<FriendshipModel> models = new ArrayList<>(rows.size());
            for (FriendshipRow row : rows) {
                if (row == null) {
                    continue;
                }
                models.add(mapRow(row, auth.userId));
            }
            return Result.success(models);
        } catch (Exception e) {
            return Result.error(ERR_NETWORK, e);
        }
    }

    @Override
    public Result<FriendshipModel> sendFriendRequest(String addresseeUserId) {
        SessionAuth auth = requireSession();
        if (auth == null) {
            return Result.error(SearchFriendUseCase.ERR_NOT_SIGNED_IN, null);
        }
        try {
            Response<List<FriendshipRow>> response = api.createFriendship(
                    auth.bearer,
                    new CreateFriendshipRequest(addresseeUserId)
            ).execute();
            if (response.code() == 409) {
                return Result.error(ERR_ALREADY_EXISTS, null);
            }
            if (!response.isSuccessful()) {
                return Result.error("HTTP_" + response.code(), null);
            }
            List<FriendshipRow> rows = response.body();
            if (rows == null || rows.isEmpty() || rows.get(0) == null) {
                return Result.success(new FriendshipModel(
                        null,
                        addresseeUserId,
                        "",
                        "",
                        0,
                        0,
                        "BABY",
                        FriendshipStatus.PENDING_OUTGOING,
                        null
                ));
            }
            return Result.success(mapRow(rows.get(0), auth.userId));
        } catch (Exception e) {
            return Result.error(ERR_NETWORK, e);
        }
    }

    @Override
    public Result<Void> acceptFriendRequest(String friendshipId) {
        SessionAuth auth = requireSession();
        if (auth == null) {
            return Result.error(SearchFriendUseCase.ERR_NOT_SIGNED_IN, null);
        }
        try {
            Response<Void> response = api.updateFriendshipStatus(
                    auth.bearer,
                    "eq." + friendshipId,
                    new UpdateFriendshipStatusRequest("ACCEPTED")
            ).execute();
            if (!response.isSuccessful()) {
                return Result.error("HTTP_" + response.code(), null);
            }
            return Result.success(null);
        } catch (Exception e) {
            return Result.error(ERR_NETWORK, e);
        }
    }

    @Override
    public Result<Void> removeOrDeclineFriendship(String friendshipId) {
        SessionAuth auth = requireSession();
        if (auth == null) {
            return Result.error(SearchFriendUseCase.ERR_NOT_SIGNED_IN, null);
        }
        try {
            Response<Void> response = api.deleteFriendship(
                    auth.bearer,
                    "eq." + friendshipId
            ).execute();
            if (!response.isSuccessful()) {
                return Result.error("HTTP_" + response.code(), null);
            }
            return Result.success(null);
        } catch (Exception e) {
            return Result.error(ERR_NETWORK, e);
        }
    }

    private FriendshipModel mapRow(FriendshipRow row, String myUserId) {
        boolean isRequester = myUserId != null && myUserId.equals(row.requesterId);
        FriendshipStatus mappedStatus;
        if ("ACCEPTED".equalsIgnoreCase(row.status)) {
            mappedStatus = FriendshipStatus.ACCEPTED;
        } else {
            mappedStatus = isRequester ? FriendshipStatus.PENDING_OUTGOING : FriendshipStatus.PENDING_INCOMING;
        }
        String otherId = row.otherUserId != null && !row.otherUserId.trim().isEmpty()
                ? row.otherUserId
                : (isRequester ? row.addresseeId : row.requesterId);
        String formattedHandle = formatHandle(row.username);
        String name = row.displayName != null && !row.displayName.trim().isEmpty()
                ? row.displayName.trim()
                : formattedHandle;
        return new FriendshipModel(
                row.id,
                otherId,
                name,
                formattedHandle,
                row.streakDays,
                row.totalSafeDays,
                row.stage != null ? row.stage : "BABY",
                mappedStatus,
                row.createdAt
        );
    }

    private static String formatHandle(String raw) {
        if (raw == null) {
            return "";
        }
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        while (clean.startsWith("@")) {
            clean = clean.substring(1).trim();
        }
        return clean.isEmpty() ? "" : "@" + clean;
    }

    private SessionAuth requireSession() {
        UserModel user = authRepository != null ? authRepository.getCurrentUser() : null;
        if (user == null || user.getId() == null || user.getId().trim().isEmpty()) {
            return null;
        }
        Result<String> tokenResult = authRepository.getValidAccessToken();
        if (tokenResult == null || !tokenResult.isSuccess() || tokenResult.getData() == null
                || tokenResult.getData().trim().isEmpty()) {
            return null;
        }
        return new SessionAuth(user.getId(), "Bearer " + tokenResult.getData());
    }

    private static final class SessionAuth {
        final String userId;
        final String bearer;

        SessionAuth(String userId, String bearer) {
            this.userId = userId;
            this.bearer = bearer;
        }
    }
}
