package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;
import com.example.expensetracker.core.domain.repository.IFriendshipRepository;

import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

public class FriendshipUseCaseTest {

    private IFriendshipRepository friendshipRepo;
    private IAuthRepository authRepo;

    @Before
    public void setUp() {
        friendshipRepo = mock(IFriendshipRepository.class);
        authRepo = mock(IAuthRepository.class);
        when(authRepo.getCurrentUser()).thenReturn(new UserModel("u1", "a@b.com", "Khôi", "khoing"));
    }

    @Test
    public void searchFriend_requiresSignedInValidHandleAndNotSelf() {
        SearchFriendUseCase useCase = new SearchFriendUseCase(friendshipRepo, authRepo);

        when(authRepo.getCurrentUser()).thenReturn(null);
        Result<LeaderboardProfileModel> guestRes = useCase.execute("@linh");
        assertFalse(guestRes.isSuccess());
        assertEquals(SearchFriendUseCase.ERR_NOT_SIGNED_IN, guestRes.getMessage());

        when(authRepo.getCurrentUser()).thenReturn(new UserModel("u1", "a@b.com", "Khôi", "khoing"));
        Result<LeaderboardProfileModel> badRes = useCase.execute("ab");
        assertFalse(badRes.isSuccess());
        assertEquals(SearchFriendUseCase.ERR_INVALID_USERNAME, badRes.getMessage());

        Result<LeaderboardProfileModel> selfRes = useCase.execute("@KhoiNg");
        assertFalse(selfRes.isSuccess());
        assertEquals(SearchFriendUseCase.ERR_CANNOT_ADD_SELF, selfRes.getMessage());

        verifyNoInteractions(friendshipRepo);
    }

    @Test
    public void searchFriend_normalizesHandleAndDetectsSameUserIdFromServer() {
        SearchFriendUseCase useCase = new SearchFriendUseCase(friendshipRepo, authRepo);
        LeaderboardProfileModel target = new LeaderboardProfileModel("u2", "Linh", "@linh_vn", 12, 20, "STUDENT");
        when(friendshipRepo.searchUserByUsername("linh_vn")).thenReturn(Result.success(target));

        Result<LeaderboardProfileModel> ok = useCase.execute("  @@Linh_VN ");
        assertTrue(ok.isSuccess());
        assertEquals("u2", ok.getData().getUserId());

        when(friendshipRepo.searchUserByUsername("alias_me")).thenReturn(Result.success(
                new LeaderboardProfileModel("u1", "Me", "@alias_me", 1, 1, "BABY")
        ));
        Result<LeaderboardProfileModel> selfById = useCase.execute("alias_me");
        assertFalse(selfById.isSuccess());
        assertEquals(SearchFriendUseCase.ERR_CANNOT_ADD_SELF, selfById.getMessage());
    }

    @Test
    public void sendFriendRequest_blocksSelfAndForwardsValidAddressee() {
        SendFriendRequestUseCase useCase = new SendFriendRequestUseCase(friendshipRepo, authRepo);

        Result<FriendshipModel> selfRes = useCase.execute("u1");
        assertFalse(selfRes.isSuccess());
        assertEquals(SearchFriendUseCase.ERR_CANNOT_ADD_SELF, selfRes.getMessage());

        FriendshipModel created = new FriendshipModel("f1", "u2", "Linh", "@linh", 10, 10, "STUDENT", FriendshipStatus.PENDING_OUTGOING, "now");
        when(friendshipRepo.sendFriendRequest("u2")).thenReturn(Result.success(created));

        Result<FriendshipModel> ok = useCase.execute(" u2 ");
        assertTrue(ok.isSuccess());
        assertEquals("f1", ok.getData().getFriendshipId());
    }

    @Test
    public void respondRemoveAndGetFriends_delegateCleanly() {
        RespondFriendRequestUseCase respond = new RespondFriendRequestUseCase(friendshipRepo);
        RemoveFriendUseCase remove = new RemoveFriendUseCase(friendshipRepo);
        GetFriendsUseCase getFriends = new GetFriendsUseCase(friendshipRepo);

        assertEquals(RespondFriendRequestUseCase.ERR_INVALID_ID, respond.execute(" ", true).getMessage());
        respond.execute("f1", true);
        verify(friendshipRepo).acceptFriendRequest("f1");

        respond.execute("f1", false);
        verify(friendshipRepo).removeOrDeclineFriendship("f1");

        remove.execute("f2");
        verify(friendshipRepo).removeOrDeclineFriendship("f2");

        when(friendshipRepo.getMyFriendships()).thenReturn(Result.success(Collections.emptyList()));
        Result<List<FriendshipModel>> listRes = getFriends.execute();
        assertTrue(listRes.isSuccess());
    }
}
