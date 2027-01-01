package com.shizuku.nettvremote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.shizuku.nettvremote.adb.AdbConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import javax.net.SocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** The Wi-Fi network the box is on. */
class HomeNetwork(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    @Suppress("DEPRECATION") // allNetworks is the simple way to look this up once
    private fun wifi(): Network? = connectivity.allNetworks.firstOrNull { network ->
        val capabilities = connectivity.getNetworkCapabilities(network)
        capabilities != null &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
    }

    fun hasWifi(): Boolean = wifi() != null

    /**
     * Sockets that always go over Wi-Fi. Without this, Android sends them over mobile data
     * whenever the Wi-Fi has no internet, and the box can't be reached.
     */
    fun socketFactory(): SocketFactory = wifi()?.socketFactory ?: SocketFactory.getDefault()

    /** Looks for devices with network debugging switched on, i.e. port 5555 open. */
    suspend fun findBoxes(): List<String> = coroutineScope {
        val network = wifi() ?: return@coroutineScope emptyList()
        val own = connectivity.getLinkProperties(network)?.linkAddresses
            ?.firstNotNullOfOrNull { it.address as? Inet4Address }?.hostAddress
            ?: return@coroutineScope emptyList()
        val prefix = own.substringBeforeLast('.')
        (1..254).map { "$prefix.$it" }.filter { it != own }.map { host ->
            async(Dispatchers.IO) { host.takeIf { isAdbPortOpen(network, it) } }
        }.awaitAll().filterNotNull()
    }

    private fun isAdbPortOpen(network: Network, host: String): Boolean = runCatching {
        network.socketFactory.createSocket().use {
            it.connect(InetSocketAddress(host, AdbConnection.DEFAULT_PORT), 600)
        }
    }.isSuccess
}
