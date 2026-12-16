package com.example.expensetracker.core.network.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FriendshipModel;
import com.example.expensetracker.core.domain.model.FriendshipStatus;
import com.example.expensetracker.core.domain.model.LeaderboardProfileModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;
import com.example.expensetracker.core.domain.usecase.SearchFriendUseCase;
import com.example.expensetracker.core.network.sync.dto.CreateFriendshipRequest;
import com.example.expensetracker.core.network.sync.dto.FriendshipRow;
import com.example.expensetracker.core.network.sync.dto.LeaderboardRow;
import com.example.expensetracker.core.network.sync.dto.SearchUserRequest;
import com.example.expensetracker.core.network.sync.dto.UpdateFriendshipStatusRequest;

import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;

public class FriendshipRepositoryTest {

    private SupabaseSyncApi api;
    private IAuthRepository authRepo;
    private FriendshipRepositoryImpl repo;

    @Before
    public void setUp() {
        api = mock(SupabaseSyncApi.class);
        authRepo = mock(IAuthRepository.class);
        when(authRepo.getCurrentUser()).thenReturn(new UserModel("me-id", "me@x.com", "Khôi", "khoing"));
        when(authRepo.getValidAccessToken()).thenReturn(Result.success("jwt-token"));
        repo = new FriendshipRepositoryImpl(api, authRepo);
    }

    @Test
    public void guestUser_returnsNotSignedIn() {
        when(authRepo.getCurrentUser()).thenReturn(null);
        assertEquals(SearchFriendUseCase.ERR_NOT_SIGNED_IN, repo.getMyFriendships().getMessage());
        assertEquals(SearchFriendUseCase.ERR_NOT_SIGNED_IN, repo.searchUserByUsername("linh").getMessage());
        assertEquals(SearchFriendUseCase.ERR_NOT_SIGNED_IN, repo.sendFriendRequest("u2").getMessage());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void searchUserByUsername_mapsNotFoundAndProfile() throws IOException {
        Call<List<LeaderboardRow>> emptyCall = mock(Call.class);
        when(emptyCall.execute()).thenReturn(Response.success(Collections.emptyList()));
        when(api.searchUserByUsername(eq("Bearer jwt-token"), any(SearchUserRequest.class))).thenReturn(emptyCall);

        Result<LeaderboardProfileModel> missing = repo.searchUserByUsername("ghost");
        assertFalse(missing.isSuccess());
        assertEquals(SearchFriendUseCase.ERR_USER_NOT_FOUND, missing.getMessage());

        LeaderboardRow row = new LeaderboardRow("Linh", "linh", 15, 25, "STUDENT");
        row.userId = "u2";
        Call<List<LeaderboardRow>> hitCall = mock(Call.class);
        when(hitCall.execute()).thenReturn(Response.success(Collections.singletonList(row)));
        when(api.searchUserByUsername(eq("Bearer jwt-token"), any(SearchUserRequest.class))).thenReturn(hitCall);

        Result<LeaderboardProfileModel> hit = repo.searchUserByUsername("@Linh");
        assertTrue(hit.isSuccess());
        assertEquals("u2", hit.getData().getUserId());
        assertEquals("@linh", hit.getData().getUsername());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void getMyFriendships_mapsIncomingOutgoingAndAccepted() throws IOException {
        FriendshipRow incoming = row("f1", "u2", "me-id", "PENDING", "u2", "Minh", "minh");
        FriendshipRow outgoing = row("f2", "me-id", "u3", "PENDING", "u3", "Trang", "trang");
        FriendshipRow accepted = row("f3", "u4", "me-id", "ACCEPTED", "u4", "Huy", "huy");

        Call<List<FriendshipRow>> call = mock(Call.class);
        when(call.execute()).thenReturn(Response.success(Arrays.asList(incoming, outgoing, accepted)));
        when(api.getMyFriendships(eq("Bearer jwt-token"), anyMap())).thenReturn(call);

        Result<List<FriendshipModel>> result = repo.getMyFriendships();
        assertTrue(result.isSuccess());
        assertEquals(3, result.getData().size());
        assertEquals(FriendshipStatus.PENDING_INCOMING, result.getData().get(0).getStatus());
        assertEquals(FriendshipStatus.PENDING_OUTGOING, result.getData().get(1).getStatus());
        assertEquals(FriendshipStatus.ACCEPTED, result.getData().get(2).getStatus());
        assertEquals("@huy", result.getData().get(2).getUsername());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sendAcceptAndDelete_handleConflictAndEqFilters() throws IOException {
        Call<List<FriendshipRow>> conflictCall = mock(Call.class);
        when(conflictCall.execute()).thenReturn(Response.error(409, ResponseBody.create(MediaType.get("text/plain"), "dup")));
        when(api.createFriendship(eq("Bearer jwt-token"), any(CreateFriendshipRequest.class))).thenReturn(conflictCall);

        Result<FriendshipModel> dup = repo.sendFriendRequest("u2");
        assertFalse(dup.isSuccess());
        assertEquals(FriendshipRepositoryImpl.ERR_ALREADY_EXISTS, dup.getMessage());

        Call<Void> patchCall = mock(Call.class);
        when(patchCall.execute()).thenReturn(Response.success(null));
        when(api.updateFriendshipStatus(eq("Bearer jwt-token"), eq("eq.f1"), any(UpdateFriendshipStatusRequest.class)))
                .thenReturn(patchCall);
        assertTrue(repo.acceptFriendRequest("f1").isSuccess());
        verify(api).updateFriendshipStatus(eq("Bearer jwt-token"), eq("eq.f1"), any(UpdateFriendshipStatusRequest.class));

        Call<Void> delCall = mock(Call.class);
        when(delCall.execute()).thenReturn(Response.success(null));
        when(api.deleteFriendship("Bearer jwt-token", "eq.f2")).thenReturn(delCall);
        assertTrue(repo.removeOrDeclineFriendship("f2").isSuccess());
        verify(api).deleteFriendship("Bearer jwt-token", "eq.f2");
    }

    private static FriendshipRow row(String id, String requester, String addressee, String status,
                                     String otherId, String name, String username) {
        FriendshipRow r = new FriendshipRow();
        r.id = id;
        r.requesterId = requester;
        r.addresseeId = addressee;
        r.status = status;
        r.otherUserId = otherId;
        r.displayName = name;
        r.username = username;
        r.streakDays = 7;
        r.totalSafeDays = 10;
        r.stage = "STUDENT";
        return r;
    }
}
