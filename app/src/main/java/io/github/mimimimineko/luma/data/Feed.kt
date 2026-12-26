package io.github.mimimimineko.luma.data

import java.time.Duration
import java.time.Instant

/** 値と、その値がいつのものか。取得に失敗しても前の値と時刻を残し、古いことを画面で示せるようにする。 */
data class Feed<out T>(
    val value: T? = null,
    val updatedAt: Instant? = null,
    val error: String? = null,
) {
    fun isStale(now: Instant, limit: Duration): Boolean =
        updatedAt == null || Duration.between(updatedAt, now) > limit
}

fun <T> Feed<T>.succeeded(value: T, at: Instant): Feed<T> = Feed(value, at, null)
fun <T> Feed<T>.failed(message: String): Feed<T> = copy(error = message)
