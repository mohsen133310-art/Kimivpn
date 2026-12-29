package net.gozar.app

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.system.OsConstants
import android.util.Log
import io.nekohasekai.libbox.InterfaceTypeCellular
import io.nekohasekai.libbox.InterfaceTypeEthernet
import io.nekohasekai.libbox.InterfaceTypeOther
import io.nekohasekai.libbox.InterfaceTypeWIFI
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface
import io.nekohasekai.libbox.PlatformInterface
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.net.NetworkInterface as JavaNetworkInterface

/** Android callback bridge for libbox. The TUN descriptor is owned by VpnService. */
object SingBoxPlatform {
    fun create(service: VpnService, openTun: (Int) -> Int): PlatformInterface {
        val handler = InvocationHandler { _, method, args ->
            val values = args ?: emptyArray()
            when (method.name) {
                "openTun" -> {
                    val options = values.firstOrNull()
                    val mtu = runCatching {
                        (options?.javaClass?.getMethod("getMtu")?.invoke(options) as? Number)?.toInt()
                    }.getOrNull() ?: 1500
                    openTun(mtu)
                }
                "autoDetectInterfaceControl" -> {
                    val fd = (values.firstOrNull() as? Number)?.toInt() ?: -1
                    if (fd >= 0) service.protect(fd)
                    null
                }
                "usePlatformAutoDetectInterfaceControl" -> true
                "getInterfaces" -> getInterfaces(service)
                "underNetworkExtension", "underAppStore", "includeAllNetworks",
                "usePlatformShell", "usePlatformBridge", "usePlatformAutoRedirect" -> false
                "startDefaultInterfaceMonitor", "closeDefaultInterfaceMonitor",
                "clearDNSCache", "registerMyInterface", "startNeighborMonitor",
                "closeNeighborMonitor" -> null
                "deviceHostname" -> Build.MANUFACTURER + " " + Build.MODEL
                "localDNSTransport" -> null
                "readWIFIState" -> {
                    val type = Class.forName("io.nekohasekai.libbox.WIFIState")
                    type.getConstructor(String::class.java, String::class.java).newInstance("", "")
                }
                "toString" -> "KimiVPN sing-box PlatformInterface"
                "hashCode" -> System.identityHashCode(service)
                "equals" -> service === values.firstOrNull()
                else -> {
                    Log.d("SingBoxPlatform", "Unhandled libbox platform callback: " + method.name)
                    when (method.returnType) {
                        java.lang.Boolean.TYPE -> false
                        java.lang.Integer.TYPE -> -1
                        java.lang.Long.TYPE -> -1L
                        java.lang.Void.TYPE -> null
                        else -> null
                    }
                }
            }
        }
        return Proxy.newProxyInstance(
            PlatformInterface::class.java.classLoader,
            arrayOf(PlatformInterface::class.java),
            handler
        ) as PlatformInterface
    }

    private fun getInterfaces(service: VpnService): List<LibboxNetworkInterface> {
        val connectivity = service.getSystemService(ConnectivityManager::class.java)
        val nativeInterfaces = runCatching { JavaNetworkInterface.getNetworkInterfaces().toList() }.getOrDefault(emptyList())
        val result = mutableListOf<LibboxNetworkInterface>()
        for (network in connectivity.allNetworks) {
            val lp = connectivity.getLinkProperties(network) ?: continue
            val caps = connectivity.getNetworkCapabilities(network) ?: continue
            val name = lp.interfaceName ?: continue
            val native = nativeInterfaces.firstOrNull { it.name == name } ?: continue
            val type = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> InterfaceTypeWIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> InterfaceTypeCellular
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> InterfaceTypeEthernet
                else -> InterfaceTypeOther
            }
            val addresses = native.interfaceAddresses.map { "${it.address.hostAddress}/${it.networkPrefixLength}" }
            val gateways = lp.routes.filter { it.destination.prefixLength == 0 }.mapNotNull { it.gateway?.hostAddress }
            val flags = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
                OsConstants.IFF_UP or OsConstants.IFF_RUNNING else 0
            result += LibboxNetworkInterface(
                index = native.index,
                mtu = runCatching { native.mtu }.getOrDefault(1500),
                name = name,
                addresses = addresses,
                flags = flags,
                type = type,
                dnsServer = lp.dnsServers.mapNotNull { it.hostAddress },
                dnsSearchDomain = lp.domains?.split(Regex("[,\\s]+"))?.filter { it.isNotBlank() } ?: emptyList(),
                gateway = gateways,
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            )
        }
        return result
    }
}
