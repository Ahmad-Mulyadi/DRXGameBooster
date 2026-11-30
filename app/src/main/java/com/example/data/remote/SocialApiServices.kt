package com.example.data.remote

import com.squareup.moshi.Json
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

data class YouTubeChannelsResponse(
  val items: List<YouTubeChannelItem>? = null,
)

data class YouTubeChannelItem(
  val id: String? = null,
  val snippet: YouTubeSnippet? = null,
  val statistics: YouTubeStatistics? = null,
)

data class YouTubeSnippet(
  val title: String? = null,
  val customUrl: String? = null,
)

data class YouTubeStatistics(
  val viewCount: String? = null,
  val subscriberCount: String? = null,
  val hiddenSubscriberCount: Boolean? = null,
  val videoCount: String? = null,
)

data class TikTokResearchUserInfoRequest(
  val username: String,
)

data class TikTokResearchUserInfoResponse(
  val data: TikTokResearchData? = null,
  val error: TikTokResearchError? = null,
)

data class TikTokResearchData(
  @Json(name = "display_name") val displayName: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "is_verified") val isVerified: Boolean? = null,
  @Json(name = "follower_count") val followerCount: Long? = null,
  @Json(name = "following_count") val followingCount: Long? = null,
  @Json(name = "likes_count") val likesCount: Long? = null,
  @Json(name = "video_count") val videoCount: Long? = null,
)

data class TikTokResearchError(
  val code: String? = null,
  val message: String? = null,
  @Json(name = "log_id") val logId: String? = null,
)

data class SocialProxyResponse(
  val youtubeSubscriberCount: Long? = null,
  val youtubeViewCount: Long? = null,
  val youtubeVideoCount: Long? = null,
  val youtubeTitle: String? = null,
  val youtubeHidden: Boolean? = null,
  val tiktokCreatorFollowerCount: Long? = null,
  val tiktokCreatorDisplayName: String? = null,
  val tiktokCreatorLikesCount: Long? = null,
  val tiktokCreatorNote: String? = null,
  val tiktokSupporterFollowerCount: Long? = null,
  val tiktokSupporterDisplayName: String? = null,
  val tiktokSupporterLikesCount: Long? = null,
  val tiktokSupporterNote: String? = null,
  val updatedAtMs: Long? = null,
)

interface YouTubeDataApiService {
  @GET("youtube/v3/channels")
  suspend fun getChannelStats(
    @Query("part") part: String = "snippet,statistics",
    @Query("id") channelId: String? = null,
    @Query("forHandle") forHandle: String? = null,
    @Query("key") apiKey: String,
  ): Response<YouTubeChannelsResponse>
}

data class TikTokOAuthTokenResponse(
  @Json(name = "access_token") val accessToken: String? = null,
  @Json(name = "expires_in") val expiresIn: Long? = null,
  @Json(name = "token_type") val tokenType: String? = null,
  val error: String? = null,
  @Json(name = "error_description") val errorDescription: String? = null,
)

interface TikTokResearchApiService {
  @FormUrlEncoded
  @POST("v2/oauth/token/")
  suspend fun fetchClientCredentialsToken(
    @Field("client_key") clientKey: String,
    @Field("client_secret") clientSecret: String,
    @Field("grant_type") grantType: String = "client_credentials",
  ): Response<TikTokOAuthTokenResponse>

  @POST("v2/research/user/info/")
  suspend fun queryUserInfo(
    @Query("fields")
    fields: String =
      "display_name,avatar_url,is_verified,follower_count,following_count,likes_count,video_count",
    @Header("Authorization") authorization: String,
    @Body request: TikTokResearchUserInfoRequest,
  ): Response<TikTokResearchUserInfoResponse>
}

interface SocialProxyApiService {
  @GET("social/counters")
  suspend fun getSocialCounters(): Response<SocialProxyResponse>
}
