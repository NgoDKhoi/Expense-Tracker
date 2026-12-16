package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;

import java.util.Locale;
import java.util.regex.Pattern;

import javax.inject.Inject;

/**
 * Normalizes and searches a real user account on Supabase by @username.
 */
public class SearchFriendUseCase {

    public static final String ERR_NOT_SIGNED_IN = "NOT_SIGNED_IN";
    public static final String ERR_INVALID_USERNAME = "INVALID_USERNAME";
    public static final String ERR_CANNOT_ADD_SELF = "CANNOT_ADD_SELF";
    public static final String ERR_USER_NOT_FOUND = "USER_NOT_FOUND";

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9_]{3,20}$");

    private final IFriendshipRepository friendshipRepository;
    private final IAuthRepository authRepository;

    @Inject
    public SearchFriendUseCase(IFriendshipRepository friendshipRepository, IAuthRepository authRepository) {
        this.friendshipRepository = friendshipRepository;
        this.authRepository = authRepository;
    }

    public Result<LeaderboardProfileModel> execute(String rawUsername) {
        UserModel currentUser = authRepository != null ? authRepository.getCurrentUser() : null;
        if (currentUser == null) {
            return Result.error(ERR_NOT_SIGNED_IN, null);
        }

        String normalized = normalizeHandle(rawUsername);
        if (normalized == null || !USERNAME_PATTERN.matcher(normalized).matches()) {
            return Result.error(ERR_INVALID_USERNAME, null);
        }

        String myHandle = normalizeHandle(currentUser.getUsername());
        if (normalized.equals(myHandle)) {
            return Result.error(ERR_CANNOT_ADD_SELF, null);
        }

        if (friendshipRepository == null) {
            return Result.error("NETWORK_ERROR", null);
        }
        Result<LeaderboardProfileModel> result = friendshipRepository.searchUserByUsername(normalized);
        if (result != null && result.isSuccess() && result.getData() != null) {
            if (currentUser.getId() != null && currentUser.getId().equals(result.getData().getUserId())) {
                return Result.error(ERR_CANNOT_ADD_SELF, null);
            }
        }
        return result != null ? result : Result.error(ERR_USER_NOT_FOUND, null);
    }

    public static String normalizeHandle(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        while (trimmed.startsWith("@")) {
            trimmed = trimmed.substring(1).trim();
        }
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
