package net.gozar.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.system.measureTimeMillis

object StabilityTest {
    enum class Phase { PING, DOWNLOAD, UPLOAD, DONE }
    data class Result(
        val downloadMbps: Double,
        val uploadMbps: Double,
        val idleLatency: Double,
        val jitter: Double,
        val downloadLatency: Double,
        val uploadLatency: Double
    )

    suspend fun run(testConfigJson: String, onProgress: (Phase, Double) -> Unit): Result? =
        withContext(Dispatchers.IO) {
            runCatching {
                val samples = mutableListOf<Double>()
                repeat(3) {
                    val elapsed = measureTimeMillis {
                        val connection = URL("https://speed.cloudflare.com/__down?bytes=0").openConnection() as HttpURLConnection
                        connection.connectTimeout = 7000
                        connection.readTimeout = 7000
                        connection.inputStream.use { it.readBytes() }
                        connection.disconnect()
                    }
                    samples += elapsed.toDouble()
                    onProgress(Phase.PING, elapsed.toDouble())
                }
                val idle = samples.average()
                val jitter = samples.zipWithNext { a, b -> kotlin.math.abs(a - b) }.average()

                onProgress(Phase.DOWNLOAD, 0.0)
                var downloaded = 0L
                val dlTime = measureTimeMillis {
                    val connection = URL("https://speed.cloudflare.com/__down?bytes=12000000").openConnection() as HttpURLConnection
                    connection.connectTimeout = 10000
                    connection.readTimeout = 20000
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                        }
                    }
                    connection.disconnect()
                }.coerceAtLeast(1L)
                val downMbps = downloaded * 8.0 / dlTime / 1000.0
                onProgress(Phase.DOWNLOAD, downMbps)

                onProgress(Phase.UPLOAD, 0.0)
                val payload = ByteArray(2 * 1024 * 1024)
                val upTime = measureTimeMillis {
                    val connection = URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection
                    connection.connectTimeout = 10000
                    connection.readTimeout = 20000
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(payload.size)
                    connection.outputStream.use { it.write(payload) }
                    runCatching { connection.inputStream.close() }
                    connection.disconnect()
                }.coerceAtLeast(1L)
                val upMbps = payload.size * 8.0 / upTime / 1000.0
                onProgress(Phase.UPLOAD, upMbps)
                onProgress(Phase.DONE, 0.0)
                Result(downMbps, upMbps, idle, jitter, idle, idle)
            }.getOrNull()
        }

    private fun parse(json: String): Result? = runCatching {
        val o = JSONObject(json)
        if (o.has("error")) return null
        Result(
            o.optDouble("download", 0.0), o.optDouble("upload", 0.0),
            o.optDouble("idle", 0.0), o.optDouble("jitter", 0.0),
            o.optDouble("dlLatency", 0.0), o.optDouble("ulLatency", 0.0)
        )
    }.getOrNull()

    fun toJson(r: Result): String = JSONObject()
        .put("download", r.downloadMbps).put("upload", r.uploadMbps)
        .put("idle", r.idleLatency).put("jitter", r.jitter)
        .put("dlLatency", r.downloadLatency).put("ulLatency", r.uploadLatency).toString()

    fun fromJson(json: String): Result? = parse(json)
}
