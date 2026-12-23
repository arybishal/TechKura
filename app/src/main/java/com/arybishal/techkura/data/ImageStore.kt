package com.arybishal.techkura.data

import java.security.MessageDigest

/**
 * Offline image cache rules (pure Kotlin, unit-testable).
 * Images are keyed by URL hash so lists, reader and phone rows all
 * share one cached file. Bounded by count + total bytes; the newest
 * stories' images are kept first.
 */
object ImageStore {
    const val MAX_IMAGES = 320
    const val MAX_IMAGE_BYTES = 600_000L
    const val MAX_TOTAL_BYTES = 28L * 1024 * 1024

    fun fileNameFor(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(url.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32) + ".img"
    }

    data class Entry(val name: String, val sizeBytes: Long, val modifiedMs: Long)

    /**
     * Which cached files to delete so count + total-size caps hold.
     * [keepNames] (images of currently cached stories) are deleted last;
     * within each group the oldest go first.
     */
    fun filesToDelete(entries: List<Entry>, keepNames: Set<String>): List<String> {
        val sorted = entries.sortedWith(
            compareBy<Entry> { it.name in keepNames }.thenBy { it.modifiedMs })
        var count = entries.size
        var total = entries.sumOf { it.sizeBytes }
        val delete = mutableListOf<String>()
        for (e in sorted) {
            if (count <= MAX_IMAGES && total <= MAX_TOTAL_BYTES) break
            delete += e.name
            count--
            total -= e.sizeBytes
        }
        return delete
    }
}
