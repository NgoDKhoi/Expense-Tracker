package com.example.expensetracker.core.network.sync;

import com.example.expensetracker.core.network.sync.dto.CategoryRow;
import com.example.expensetracker.core.network.sync.dto.CreateFriendshipRequest;
import com.example.expensetracker.core.network.sync.dto.FriendshipRow;
import com.example.expensetracker.core.network.sync.dto.LeaderboardRow;
import com.example.expensetracker.core.network.sync.dto.LoanRow;
import com.example.expensetracker.core.network.sync.dto.SearchUserRequest;
import com.example.expensetracker.core.network.sync.dto.TransactionRow;
import com.example.expensetracker.core.network.sync.dto.UpdateFriendshipStatusRequest;
import com.example.expensetracker.core.network.sync.dto.WalletRow;

import java.util.List;
import java.util.Map;

import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Headers;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;
import retrofit2.http.Streaming;

/**
 * PostgREST endpoints for the sync tables. The apikey header is added by NetworkModule.
 * Push: bulk upsert on (user_id, id). "columns" limits the insert to the client's columns,
 * so user_id and synced_at always come from the server.
 * Pull: rows with synced_at after a cursor, oldest first. synced = "gt.<ISO time>".
 */
public interface SupabaseSyncApi {
    String UPSERT = "Prefer: resolution=merge-duplicates,return=minimal";

    @Headers(UPSERT)
    @POST("rest/v1/wallets?on_conflict=user_id,id&columns=id,name,initial_balance,color_hex,icon_name,updated_at,deleted")
    Call<Void> upsertWallets(@Header("Authorization") String bearer, @Body List<WalletRow> rows);

    @Headers(UPSERT)
    @POST("rest/v1/categories?on_conflict=user_id,id&columns=id,name,type,color_hex,icon_name,updated_at,deleted")
    Call<Void> upsertCategories(@Header("Authorization") String bearer, @Body List<CategoryRow> rows);

    @Headers(UPSERT)
    @POST("rest/v1/transactions?on_conflict=user_id,id&columns=id,wallet_id,amount,type,category,title,note,occurred_at,updated_at,deleted,image_path")
    Call<Void> upsertTransactions(@Header("Authorization") String bearer, @Body List<TransactionRow> rows);

    @Headers(UPSERT)
    @POST("rest/v1/loans?on_conflict=user_id,id&columns=id,wallet_id,type,counterparty_name,amount,paid_amount,status,due_date_millis,created_at_millis,settled_at_millis,note,reminder_count,last_reminded_at_millis,updated_at,deleted")
    Call<Void> upsertLoans(@Header("Authorization") String bearer, @Body List<LoanRow> rows);

    @GET("rest/v1/wallets?order=synced_at.asc")
    Call<List<WalletRow>> pullWallets(@Header("Authorization") String bearer, @Query("synced_at") String synced, @Query("limit") int limit);

    @GET("rest/v1/categories?order=synced_at.asc")
    Call<List<CategoryRow>> pullCategories(@Header("Authorization") String bearer, @Query("synced_at") String synced, @Query("limit") int limit);

    @GET("rest/v1/transactions?order=synced_at.asc")
    Call<List<TransactionRow>> pullTransactions(@Header("Authorization") String bearer, @Query("synced_at") String synced, @Query("limit") int limit);

    @GET("rest/v1/loans?order=synced_at.asc")
    Call<List<LoanRow>> pullLoans(@Header("Authorization") String bearer, @Query("synced_at") String synced, @Query("limit") int limit);

    @Headers(UPSERT)
    @POST("rest/v1/leaderboard_profiles?on_conflict=user_id&columns=display_name,username,streak_days,total_safe_days,stage")
    Call<Void> upsertLeaderboardProfile(@Header("Authorization") String bearer, @Body List<LeaderboardRow> rows);

    @GET("rest/v1/leaderboard_profiles?order=streak_days.desc")
    Call<List<LeaderboardRow>> getLeaderboardProfiles(@Header("Authorization") String bearer, @Query("limit") int limit);

    @POST("rest/v1/rpc/search_user_by_username")
    Call<List<LeaderboardRow>> searchUserByUsername(@Header("Authorization") String bearer, @Body SearchUserRequest body);

    @POST("rest/v1/rpc/get_my_friendships_with_profiles")
    Call<List<FriendshipRow>> getMyFriendships(@Header("Authorization") String bearer, @Body Map<String, Object> body);

    @Headers("Prefer: return=representation")
    @POST("rest/v1/friendships")
    Call<List<FriendshipRow>> createFriendship(@Header("Authorization") String bearer, @Body CreateFriendshipRequest body);

    @Headers("Prefer: return=minimal")
    @PATCH("rest/v1/friendships")
    Call<Void> updateFriendshipStatus(@Header("Authorization") String bearer, @Query("id") String idFilter,
                                      @Body UpdateFriendshipStatusRequest body);

    @Headers("Prefer: return=minimal")
    @DELETE("rest/v1/friendships")
    Call<Void> deleteFriendship(@Header("Authorization") String bearer, @Query("id") String idFilter);

    // Receipt photos in the private "receipts" bucket (supabase/receipt_storage.sql). path = <user_id>/<uuid>/<file>.
    @Headers("x-upsert: true")
    @POST("storage/v1/object/receipts/{path}")
    Call<Void> uploadReceipt(@Header("Authorization") String bearer, @Path(value = "path", encoded = true) String path,
                             @Body RequestBody photo);

    @Streaming
    @GET("storage/v1/object/authenticated/receipts/{path}")
    Call<ResponseBody> downloadReceipt(@Header("Authorization") String bearer, @Path(value = "path", encoded = true) String path);

    @DELETE("storage/v1/object/receipts/{path}")
    Call<Void> deleteReceipt(@Header("Authorization") String bearer, @Path(value = "path", encoded = true) String path);
}
