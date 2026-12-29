package net.gozar.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds sing-box 1.14.x configuration from the app's normalized ProxyConfig model.
 * Kept separate from ConfigBuilder until the Android libbox service bridge is complete.
 */
object SingBoxConfigBuilder {
    fun build(config: ProxyConfig, mtu: Int = 1500, directOnly: Boolean = false, logLevel: String = "warn"): String {
        require(config.address.isNotBlank()) { "Server address is required" }
        require(config.port in 1..65535) { "Server port is invalid" }
        require(mtu in 576..9000) { "MTU is invalid" }

        val outbounds = JSONArray()
            .put(if (directOnly) directOutbound("proxy") else buildProxyOutbound(config))
            .put(directOutbound("direct"))
            .put(JSONObject().put("type", "block").put("tag", "block"))

        val inbound = JSONObject()
            .put("type", "tun")
            .put("tag", "tun-in")
            .put("address", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
            .put("mtu", mtu)
            .put("auto_route", true)
            .put("strict_route", true)
            .put("stack", "mixed")

        val root = JSONObject()
            .put("log", JSONObject().put("level", logLevel))
            .put("dns", JSONObject()
                .put("servers", JSONArray().put(JSONObject()
                    .put("type", "udp").put("tag", "dns-main").put("server", "1.1.1.1")))
                .put("final", "dns-main")
                .put("strategy", "ipv4_only"))
            .put("inbounds", JSONArray().put(inbound))
            .put("outbounds", outbounds)
            .put("route", JSONObject()
                .put("auto_detect_interface", true)
                .put("final", if (directOnly) "direct" else "proxy")
                .put("rules", JSONArray().put(
                    JSONObject().put("ip_is_private", true).put("outbound", "direct")
                )))
        return root.toString()
    }

    fun buildProxyOutbound(config: ProxyConfig): JSONObject {
        val type = config.protocol.trim().lowercase()
        val outbound = JSONObject()
            .put("type", type)
            .put("tag", "proxy")
            .put("server", config.address)
            .put("server_port", config.port)

        when (type) {
            "vless" -> {
                require(config.uuid.isNotBlank()) { "VLESS UUID is required" }
                outbound.put("uuid", config.uuid)
                if (config.flow.isNotBlank()) outbound.put("flow", config.flow)
                if (config.encryption.isNotBlank() && config.encryption != "none") {
                    outbound.put("encryption", config.encryption)
                }
            }
            "vmess" -> {
                require(config.uuid.isNotBlank()) { "VMess UUID is required" }
                outbound.put("uuid", config.uuid)
                outbound.put("security", config.encryption.ifBlank { "auto" })
                outbound.put("alter_id", config.alterId.coerceAtLeast(0))
            }
            "trojan" -> {
                require(config.password.isNotBlank()) { "Trojan password is required" }
                outbound.put("password", config.password)
            }
            "shadowsocks" -> {
                require(config.password.isNotBlank()) { "Shadowsocks password is required" }
                require(config.method.isNotBlank()) { "Shadowsocks method is required" }
                outbound.put("method", config.method)
                outbound.put("password", config.password)
            }
            "socks", "http" -> {
                if (config.uuid.isNotBlank()) outbound.put("username", config.uuid)
                if (config.password.isNotBlank()) outbound.put("password", config.password)
            }
            else -> throw IllegalArgumentException("Unsupported sing-box outbound: $type")
        }

        addTls(outbound, config, type)
        addTransport(outbound, config)
        return outbound
    }

    private fun addTls(outbound: JSONObject, config: ProxyConfig, type: String) {
        val security = config.security.trim().lowercase()
        val reality = security == "reality"
        if (!reality && security != "tls" && type != "trojan") return

        val tls = JSONObject()
            .put("enabled", true)
            .put("server_name", config.sni.ifBlank {
                config.host.substringBefore(",").trim().ifBlank { config.address }
            })
            .put("insecure", config.allowInsecure)

        if (config.alpn.isNotBlank()) tls.put("alpn", csv(config.alpn))
        if (config.fingerprint.isNotBlank() && config.fingerprint != "none") {
            tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", config.fingerprint))
        }
        if (reality) {
            require(config.publicKey.isNotBlank()) { "Reality public key is required" }
            tls.put("reality", JSONObject()
                .put("enabled", true)
                .put("public_key", config.publicKey)
                .put("short_id", config.shortId))
        }
        outbound.put("tls", tls)
    }

    private fun addTransport(outbound: JSONObject, config: ProxyConfig) {
        val network = when (config.network.trim().lowercase()) {
            "", "raw", "tcp" -> "tcp"
            "websocket" -> "ws"
            "h2", "http2" -> "http"
            else -> config.network.trim().lowercase()
        }
        if (network == "tcp") return

        val transport = JSONObject()
        when (network) {
            "ws" -> {
                transport.put("type", "ws").put("path", config.path.ifBlank { "/" })
                if (config.host.isNotBlank()) transport.put("headers", JSONObject().put("Host", config.host))
            }
            "grpc" -> {
                transport.put("type", "grpc").put("service_name", config.serviceName)
                if (config.host.isNotBlank()) transport.put("authority", config.host)
            }
            "http" -> {
                transport.put("type", "http").put("path", config.path.ifBlank { "/" })
                if (config.host.isNotBlank()) transport.put("host", csv(config.host))
            }
            "httpupgrade" -> {
                transport.put("type", "httpupgrade").put("path", config.path.ifBlank { "/" })
                if (config.host.isNotBlank()) transport.put("host", config.host)
            }
            else -> throw IllegalArgumentException("Unsupported sing-box transport: $network")
        }
        outbound.put("transport", transport)
    }

    private fun directOutbound(tag: String) = JSONObject().put("type", "direct").put("tag", tag)

    private fun csv(value: String): JSONArray = JSONArray().also { result ->
        value.split(",").map(String::trim).filter(String::isNotEmpty).forEach(result::put)
    }
}
