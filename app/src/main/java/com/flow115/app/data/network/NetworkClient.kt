package com.flow115.app.data.network

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class NetworkClient(private val sessionStore: SessionStore) {

    /**
     * 核心 API OkHttpClient：动态注入当前 115 Cookie 与一致的 User-Agent。
     */
    val apiOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
                .header("User-Agent", SessionStore.USER_AGENT)
            val cookie = sessionStore.currentCookie
            if (cookie.isNotBlank() && original.header("Cookie").isNullOrBlank()) {
                builder.header("Cookie", cookie)
            }
            chain.proceed(builder.build())
        }
        .build()

    /**
     * Media3 专用 OkHttpClient：独立的连接池与较高并发，确保短视频流与目录 API 互不阻塞。
     */
    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(16, 3, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
                .header("User-Agent", SessionStore.USER_AGENT)
            val cookie = sessionStore.currentCookie
            if (cookie.isNotBlank()) {
                builder.header("Cookie", cookie)
            }
            chain.proceed(builder.build())
        }
        .build()

    /**
     * Coil 缩略图专用 OkHttpClient：独立 Dispatcher 并拦截 115 过期重定向图 (err/401.png)。
     */
    val imageOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        })
        .connectionPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(ExpiredThumbnailInterceptor())
        .build()

    val apiService: Api115Service = Retrofit.Builder()
        .baseUrl("https://webapi.115.com/")
        .client(apiOkHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(Api115Service::class.java)
}

private class ExpiredThumbnailInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val finalUrl = response.request.url.toString()
        if (finalUrl.contains("err/401.png") || finalUrl.contains("err/413.jpg")) {
            response.close()
            return Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("115 Thumbnail Expired")
                .body("Expired".toResponseBody("text/plain".toMediaType()))
                .build()
        }
        return response
    }
}
