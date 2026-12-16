package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;

import javax.inject.Inject;

/**
 * Accepts or declines an incoming pending friend request.
 */
public class RespondFriendRequestUseCase {

    public static final String ERR_INVALID_ID = "INVALID_ID";

    private final IFriendshipRepository friendshipRepository;

    @Inject
    public RespondFriendRequestUseCase(IFriendshipRepository friendshipRepository) {
        this.friendshipRepository = friendshipRepository;
    }

    public Result<Void> execute(String friendshipId, boolean accept) {
        String id = friendshipId != null ? friendshipId.trim() : "";
        if (id.isEmpty()) {
            return Result.error(ERR_INVALID_ID, null);
        }
        return accept
                ? friendshipRepository.acceptFriendRequest(id)
                : friendshipRepository.removeOrDeclineFriendship(id);
    }
}
