package com.flow115.app.data.network

import com.flow115.app.data.model.BaseResponse
import com.flow115.app.data.model.FilesResponse
import com.flow115.app.data.model.VideoInfoResponse
import retrofit2.http.Field
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface Api115Service {

    @GET("files")
    suspend fun getFiles(
        @Query("cid") cid: String,
        @Query("show_dir") showDir: Int = 1,
        @Query("aid") aid: Int = 1,
        @Query("asc") asc: Int = 0,
        @Query("o") order: String = "user_ptime",
        @Query("limit") limit: Int = 115,
        @Query("natsort") natSort: Int = 1,
        @Query("format") format: String = "json",
        @Query("offset") offset: Int = 0,
        @Query("fc_mix") fcMix: Int = 0
    ): FilesResponse

    /**
     * 115 原版收藏夹（星标文件/文件夹）
     */
    @GET("files")
    suspend fun getStarredFiles(
        @Query("aid") aid: Int = 1,
        @Query("cid") cid: String = "0",
        @Query("star") star: Int = 1,
        @Query("offset") offset: Int = 0,
        @Query("limit") limit: Int = 115,
        @Query("type") type: Int = 0,
        @Query("show_dir") showDir: Int = 1,
        @Query("count_folders") countFolders: Int = 1,
        @Query("format") format: String = "json",
        @Query("asc") asc: Int = 0,
        @Query("o") order: String = "star_time",
        @Query("fc_mix") fcMix: Int = 0
    ): FilesResponse

    @GET("files/search")
    suspend fun searchFiles(
        @Query("cid") cid: String = "0",
        @Query("search_value") query: String,
        @Query("aid") aid: Int = 1,
        @Query("offset") offset: Int = 0,
        @Query("limit") limit: Int = 100,
        @Query("type") type: Int? = null,
        @Query("format") format: String = "json"
    ): FilesResponse

    @FormUrlEncoded
    @POST("files/star")
    suspend fun setStar(
        @Field("file_id") fileId: String,
        @Field("star") star: String
    ): BaseResponse

    /**
     * 115 目录排序必须先通过 POST files/order 提交，否则 GET files 会忽略 o/asc 参数
     */
    @FormUrlEncoded
    @POST("files/order")
    suspend fun updateFolderOrder(
        @FieldMap body: Map<String, String>
    ): BaseResponse

    @GET("https://115vod.com/webapi/files/video")
    suspend fun getVideoInfo(
        @Query("pickcode") pickCode: String,
        @Query("share_id") shareId: String = "0",
        @Query("local") local: String = "1"
    ): VideoInfoResponse

    @FormUrlEncoded
    @POST("files/history")
    suspend fun updateVideoHistory(
        @FieldMap body: Map<String, String>
    ): BaseResponse
}
