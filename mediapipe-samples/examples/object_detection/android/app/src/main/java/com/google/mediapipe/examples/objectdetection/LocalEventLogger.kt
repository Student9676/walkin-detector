/*
 * Copyright 2026 The MediaPipe Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.mediapipe.examples.objectdetection

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Persists doorway automation and timer logs locally in app-private storage
 * (`filesDir/doorway_logs/yyyy-MM-dd.log`) with automatic 7-day retention.
 */
class LocalEventLogger(context: Context) {
    private val logDir = File(context.applicationContext.filesDir, LOG_DIR_NAME)
    private val executor = Executors.newSingleThreadExecutor()
    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timestampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private var lastPrunedDay: String? = null

    init {
        executor.execute {
            runCatching {
                ensureDir()
                val now = Date()
                pruneOldLogsLocked(now)
                appendRawLocked(
                    now,
                    "SESSION_START | device=${Build.MANUFACTURER} ${Build.MODEL} " +
                        "android=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) " +
                        "tz=${TimeZone.getDefault().id} retentionDays=$RETENTION_DAYS",
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed to initialize local event logger", err)
            }
        }
    }

    /** Appends [displayMessage] along with structured troubleshooting [details]. */
    fun log(displayMessage: String, details: String? = null) {
        val now = Date()
        val entry =
            if (details.isNullOrBlank()) displayMessage
            else "$displayMessage | $details"
        executor.execute {
            runCatching {
                ensureDir()
                pruneOldLogsLocked(now)
                appendRawLocked(now, entry)
            }.onFailure { err ->
                Log.w(TAG, "Failed to write local event log", err)
            }
        }
    }

    /** One hour's worth of saved plain-text log lines with a formatted display header. */
    data class HourlyLogGroup(
        val id: String,
        val formattedHeader: String,
        val lines: List<String>,
    )

    /** Reads all retained logs grouped by hour (newest day/hour first). */
    fun readHourlyLogGroups(): List<HourlyLogGroup> {
        val files =
            logDir.listFiles { file -> file.isFile && file.name.endsWith(".log") }
                ?.sortedByDescending { it.name }
                .orEmpty()
        if (files.isEmpty()) return emptyList()

        val parseHour = SimpleDateFormat("yyyy-MM-dd HH", Locale.US)
        val displayHour = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
        val parseDay = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val displayDay = SimpleDateFormat("MMM d, yyyy", Locale.US)

        val byHour = LinkedHashMap<String, MutableList<String>>()
        for (file in files) {
            val lines =
                runCatching { file.readLines() }.getOrDefault(emptyList())
                    .filter { it.isNotBlank() }
            for (line in lines.asReversed()) {
                val hourKey =
                    if (line.length >= 13 && line[4] == '-' && line[7] == '-' && line[10] == ' ') {
                        line.substring(0, 13)
                    } else {
                        file.name.removeSuffix(".log")
                    }
                byHour.getOrPut(hourKey) { mutableListOf() }.add(line)
            }
        }

        return byHour.entries.map { (hourKey, entries) ->
            val header =
                if (hourKey.length == 13) {
                    runCatching { parseHour.parse(hourKey)?.let(displayHour::format) }.getOrNull()
                        ?: "$hourKey:00"
                } else {
                    runCatching { parseDay.parse(hourKey)?.let(displayDay::format) }.getOrNull()
                        ?: hourKey
                }
            HourlyLogGroup(
                id = hourKey,
                formattedHeader = header,
                lines = entries,
            )
        }
    }

    fun close() {
        executor.shutdown()
    }

    private fun ensureDir() {
        if (!logDir.exists()) {
            logDir.mkdirs()
        }
    }

    private fun appendRawLocked(now: Date, message: String) {
        val dayKey = dayFormat.format(now)
        val file = File(logDir, "$dayKey.log")
        val line = "${timestampFormat.format(now)} | $message\n"
        FileWriter(file, true).use { writer -> writer.write(line) }
    }

    private fun pruneOldLogsLocked(now: Date) {
        val todayKey = dayFormat.format(now)
        if (todayKey == lastPrunedDay) return
        lastPrunedDay = todayKey

        val cutoffMs = now.time - TimeUnit.DAYS.toMillis(RETENTION_DAYS)
        logDir.listFiles { file -> file.isFile && file.name.endsWith(".log") }?.forEach { file ->
            val fileDayMs =
                runCatching {
                    val nameDate = file.name.removeSuffix(".log")
                    dayFormat.parse(nameDate)?.time
                }.getOrNull() ?: file.lastModified()
            if (fileDayMs < cutoffMs) {
                file.delete()
            }
        }
    }

    companion object {
        private const val TAG = "LocalEventLogger"
        const val LOG_DIR_NAME = "doorway_logs"
        private const val RETENTION_DAYS = 7L
    }
}
