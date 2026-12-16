package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;

import javax.inject.Inject;

/**
 * Cancels an outgoing friend request or removes an accepted friendship.
 */
public class RemoveFriendUseCase {

    private final IFriendshipRepository friendshipRepository;

    @Inject
    public RemoveFriendUseCase(IFriendshipRepository friendshipRepository) {
        this.friendshipRepository = friendshipRepository;
    }

    public Result<Void> execute(String friendshipId) {
        String id = friendshipId != null ? friendshipId.trim() : "";
        if (id.isEmpty()) {
            return Result.error(RespondFriendRequestUseCase.ERR_INVALID_ID, null);
        }
        return friendshipRepository.removeOrDeclineFriendship(id);
    }
}
