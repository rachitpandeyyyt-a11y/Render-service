package com.example.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Single lazily-created OkHttpClient shared across all network services so the app
 * maintains one Dispatcher thread pool and one ConnectionPool and avoids allocating
 * multiple HTTP stacks synchronously on the Main Thread during cold startup.
 */
object SharedHttpClient {
    val base: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun withTimeouts(connectSec: Long, readSec: Long, writeSec: Long = 15L): OkHttpClient =
        base.newBuilder()
            .connectTimeout(connectSec, TimeUnit.SECONDS)
            .readTimeout(readSec, TimeUnit.SECONDS)
            .writeTimeout(writeSec, TimeUnit.SECONDS)
            .build()
}
