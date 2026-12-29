package net.gozar.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

object SingBoxProbe {
    suspend fun measureDelay(config: ProxyConfig): Long = withContext(Dispatchers.IO) {
        runCatching {
            val started = System.nanoTime()
            Socket().use { it.connect(InetSocketAddress(config.address, config.port), 5000) }
            (System.nanoTime() - started) / 1_000_000L
        }.getOrDefault(-1L)
    }
}
