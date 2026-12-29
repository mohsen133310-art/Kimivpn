package net.gozar.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SingBoxConfigBuilderTest {
    private fun profile(protocol: String) = ProxyConfig(
        name = "test",
        protocol = protocol,
        address = "example.com",
        port = 443,
        uuid = "00000000-0000-0000-0000-000000000001",
        password = "test-password",
        method = "aes-128-gcm",
        security = "tls",
        sni = "example.com"
    )

    @Test
    fun emitsSingBoxTunAndRouteSections() {
        val json = JSONObject(SingBoxConfigBuilder.build(profile("vless")))
        assertEquals("tun", json.getJSONArray("inbounds").getJSONObject(0).getString("type"))
        assertEquals("proxy", json.getJSONObject("route").getString("final"))
        assertTrue(json.getJSONObject("route").getBoolean("auto_detect_interface"))
    }

    @Test
    fun supportsTheSixRequestedOutboundTypes() {
        listOf("vless", "vmess", "socks", "shadowsocks", "http", "trojan").forEach { protocol ->
            val json = JSONObject(SingBoxConfigBuilder.build(profile(protocol)))
            assertEquals(protocol, json.getJSONArray("outbounds").getJSONObject(0).getString("type"))
        }
    }

    @Test
    fun mapsWebSocketAndTlsOptions() {
        val config = profile("vless").copy(
            network = "ws", path = "/socket", host = "cdn.example.com", fingerprint = "chrome"
        )
        val outbound = SingBoxConfigBuilder.buildProxyOutbound(config)
        assertEquals("ws", outbound.getJSONObject("transport").getString("type"))
        assertEquals("/socket", outbound.getJSONObject("transport").getString("path"))
        assertEquals("example.com", outbound.getJSONObject("tls").getString("server_name"))
    }

    @Test
    fun mapsRealityOptions() {
        val config = profile("vless").copy(security = "reality", publicKey = "public-key", shortId = "1234")
        val reality = SingBoxConfigBuilder.buildProxyOutbound(config).getJSONObject("tls").getJSONObject("reality")
        assertTrue(reality.getBoolean("enabled"))
        assertEquals("public-key", reality.getString("public_key"))
        assertEquals("1234", reality.getString("short_id"))
    }
}
