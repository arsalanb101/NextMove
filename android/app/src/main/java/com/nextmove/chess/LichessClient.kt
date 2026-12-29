package com.nextmove.chess

import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class LichessClient {

    private val client = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun getAccount(token: String): String {

        return withContext(Dispatchers.IO) {

            val request = Request.Builder()
                .url("https://lichess.org/api/account")
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(request).execute().use { response ->

                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }

                val body = response.body.string()
                val json = JSONObject(body)

                json.getString("id")
            }
        }
    }

    fun streamGame(
        token: String,
        gameId: String
    ): Flow<JSONObject> = callbackFlow {

        val streamClient = client.newBuilder()
            .callTimeout(0, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()

        val request = Request.Builder()
            .url("https://lichess.org/api/board/game/stream/$gameId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        val call = streamClient.newCall(request)

        call.enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {
                close(e)
            }

            override fun onResponse(call: Call, response: Response) {

                try {
                    response.use {

                        if (!response.isSuccessful) {
                            throw IOException("HTTP ${response.code}")
                        }

                        val source = response.body.source()

                        while (true) {

                            val line = source.readUtf8Line() ?: break

                            if (line.isBlank()) continue

                            val event = JSONObject(line)

                            if (trySendBlocking(event).isFailure) {
                                break
                            }
                        }
                    }

                    close()

                } catch (e: Exception) {
                    close(e)
                }
            }
        })

        awaitClose {
            call.cancel()
        }
    }

    suspend fun submitMove(
        token: String,
        gameId: String,
        move: String
    ): Int {

        return withContext(Dispatchers.IO) {

            val request = Request.Builder()
                .url(
                    "https://lichess.org/api/board/game/$gameId/move/$move"
                )
                .header("Authorization", "Bearer $token")
                .post(ByteArray(0).toRequestBody())
                .build()

            val moveClient = client.newBuilder()
                .retryOnConnectionFailure(false)
                .build()

            moveClient.newCall(request).execute().use { response ->
                response.code
            }
        }
    }
}