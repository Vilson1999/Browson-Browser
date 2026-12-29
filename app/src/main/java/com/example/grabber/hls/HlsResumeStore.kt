package com.example.grabber.hls

import java.io.File

data class HlsResumeState(
    val playlistUrl: String,
    val totalSegments: Int,
    val completedIndices: Set<Int>
)

/**
 * Lightweight persisted checkpoint tracking which HLS segment indices have already been
 * downloaded and verified inside a download's work directory so paused or interrupted
 * downloads resume without re-fetching completed segments.
 */
object HlsResumeStore {
    private const val STATE_FILE_NAME = ".hls_resume.txt"

    @Synchronized
    fun load(workDir: File, playlistUrl: String): HlsResumeState {
        val file = File(workDir, STATE_FILE_NAME)
        if (!file.exists()) {
            return HlsResumeState(playlistUrl = playlistUrl, totalSegments = 0, completedIndices = emptySet())
        }
        return runCatching {
            val lines = file.readLines(Charsets.UTF_8)
            val savedUrl = lines.getOrNull(0)?.trim().orEmpty()
            if (savedUrl != playlistUrl.trim()) {
                return@runCatching HlsResumeState(playlistUrl = playlistUrl, totalSegments = 0, completedIndices = emptySet())
            }
            val total = lines.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
            val indices = lines.getOrNull(2)
                ?.split(',')
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.toSet()
                .orEmpty()
            HlsResumeState(
                playlistUrl = savedUrl,
                totalSegments = total,
                completedIndices = indices
            )
        }.getOrDefault(HlsResumeState(playlistUrl = playlistUrl, totalSegments = 0, completedIndices = emptySet()))
    }

    @Synchronized
    fun markCompleted(workDir: File, playlistUrl: String, totalSegments: Int, index: Int) {
        if (index < 0) return
        if (!workDir.exists()) workDir.mkdirs()
        val current = load(workDir, playlistUrl)
        val updated = current.completedIndices + index
        save(workDir, playlistUrl, maxOf(current.totalSegments, totalSegments), updated)
    }

    @Synchronized
    fun unmarkCompleted(workDir: File, playlistUrl: String, index: Int) {
        if (index < 0) return
        val current = load(workDir, playlistUrl)
        if (index !in current.completedIndices) return
        save(workDir, playlistUrl, current.totalSegments, current.completedIndices - index)
    }

    @Synchronized
    fun save(workDir: File, playlistUrl: String, totalSegments: Int, completedIndices: Set<Int>) {
        runCatching {
            if (!workDir.exists()) workDir.mkdirs()
            val target = File(workDir, STATE_FILE_NAME)
            val tmp = File(workDir, "$STATE_FILE_NAME.tmp")
            val sortedCsv = completedIndices.sorted().joinToString(",")
            tmp.writeText("${playlistUrl.trim()}\n$totalSegments\n$sortedCsv\n", Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    @Synchronized
    fun clear(workDir: File) {
        runCatching { File(workDir, STATE_FILE_NAME).delete() }
        runCatching { File(workDir, "$STATE_FILE_NAME.tmp").delete() }
    }
}
