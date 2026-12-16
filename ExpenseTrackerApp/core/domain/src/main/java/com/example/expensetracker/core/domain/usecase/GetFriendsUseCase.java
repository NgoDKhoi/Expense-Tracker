package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;

import java.util.List;

import javax.inject.Inject;

/**
 * Fetches all accepted friends and pending friend requests for the signed-in user.
 */
public class GetFriendsUseCase {

    private final IFriendshipRepository friendshipRepository;

    @Inject
    public GetFriendsUseCase(IFriendshipRepository friendshipRepository) {
        this.friendshipRepository = friendshipRepository;
    }

    public Result<List<FriendshipModel>> execute() {
        return friendshipRepository.getMyFriendships();
    }
}
