package com.example.expensetracker.core.domain.repository;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;

import java.util.List;

/**
 * Remote contract for two-way friend discovery, requests, and management.
 */
public interface IFriendshipRepository {

    Result<LeaderboardProfileModel> searchUserByUsername(String username);

    Result<List<FriendshipModel>> getMyFriendships();

    Result<FriendshipModel> sendFriendRequest(String addresseeUserId);

    Result<Void> acceptFriendRequest(String friendshipId);

    Result<Void> removeOrDeclineFriendship(String friendshipId);
}
