package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;

import javax.inject.Inject;

/**
 * Sends a two-way friend request to another signed-up user.
 */
public class SendFriendRequestUseCase {

    public static final String ERR_INVALID_USER = "INVALID_USER";

    private final IFriendshipRepository friendshipRepository;
    private final IAuthRepository authRepository;

    @Inject
    public SendFriendRequestUseCase(IFriendshipRepository friendshipRepository, IAuthRepository authRepository) {
        this.friendshipRepository = friendshipRepository;
        this.authRepository = authRepository;
    }

    public Result<FriendshipModel> execute(String addresseeUserId) {
        UserModel currentUser = authRepository != null ? authRepository.getCurrentUser() : null;
        if (currentUser == null) {
            return Result.error(SearchFriendUseCase.ERR_NOT_SIGNED_IN, null);
        }
        String target = addresseeUserId != null ? addresseeUserId.trim() : "";
        if (target.isEmpty()) {
            return Result.error(ERR_INVALID_USER, null);
        }
        if (target.equals(currentUser.getId())) {
            return Result.error(SearchFriendUseCase.ERR_CANNOT_ADD_SELF, null);
        }
        return friendshipRepository.sendFriendRequest(target);
    }
}
