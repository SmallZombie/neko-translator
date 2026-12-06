package me.avgt.s9e.common.debug

import java.util.concurrent.ConcurrentHashMap

/** In-flight translation jobs for the debug screen. */
object TranslationDebug {
    class Job(val text: String, val language: String, val kind: String) {
        val queuedAt: Long = System.nanoTime()

        @Volatile
        private var startedAt = 0L

        val waiting: Boolean
            get() = startedAt == 0L

        fun millis(): Long {
            val since = if (startedAt == 0L) queuedAt else startedAt
            return (System.nanoTime() - since) / 1_000_000
        }

        fun start() {
            startedAt = System.nanoTime()
        }
    }

    private val jobs = ConcurrentHashMap<String, Job>()

    fun begin(key: String, text: String, language: String, kind: String): Job {
        val job = Job(text, language, kind)
        jobs[key] = job
        return job
    }

    fun end(key: String) {
        jobs.remove(key)
    }

    fun snapshot(): List<Job> = jobs.values.sortedBy { it.queuedAt }
}
