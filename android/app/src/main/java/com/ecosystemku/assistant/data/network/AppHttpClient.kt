package com.ecosystemku.assistant.data.network

import okhttp3.OkHttpClient

/**
 * Shared singleton [OkHttpClient] providing a single `ConnectionPool` and
 * `Dispatcher` across the app. Feature clients derive custom timeouts via
 * `AppHttpClient.shared.newBuilder()...build()`.
 */
object AppHttpClient {
    val shared: OkHttpClient = OkHttpClient.Builder().build()
}
