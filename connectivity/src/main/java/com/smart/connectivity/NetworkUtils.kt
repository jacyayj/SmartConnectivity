package com.smart.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/**
 * 增强型网络工具类
 * 提供：Ping校验、域名解析、IP获取、VPN检测、代理检测、信号强度获取等功能
 */
object NetworkUtils {

    /**
     * 检查指定的地址是否可以连通（通过 Socket 握手模拟 Ping）
     * 相比 InetAddress.isReachable 更准确，无需 ICMP 权限
     *
     * @param host 目标地址 (如 "8.8.8.8")
     * @param port 端口 (默认 53 DNS 端口)
     * @param timeout 超时 (毫秒)
     */
    suspend fun ping(
        host: String,
        port: Int = 53,
        timeout: Int = 2000
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeout)
                true
            }
        }.getOrDefault(false)
    }

    /**
     * 快速判断互联网连通性（默认校验阿里 DNS）
     */
    suspend fun hasInternetAccess(): Boolean = ping("223.5.5.5")

    /**
     * 根据域名解析获取其所有的 IP 地址，支持过滤 IPv4 和 IPv6
     *
     * @param host 域名 (如 "www.baidu.com")
     * @param includeIPv4 是否包含 IPv4 地址
     * @param includeIPv6 是否包含 IPv6 地址
     * @return IP 地址列表
     */
    suspend fun resolveDomain(
        host: String,
        includeIPv4: Boolean = true,
        includeIPv6: Boolean = true
    ): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            InetAddress.getAllByName(host).filter { address ->
                (includeIPv4 && address is Inet4Address) ||
                (includeIPv6 && address is Inet6Address)
            }.map { it.hostAddress ?: "" }.filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    /**
     * 获取设备当前的 IP 地址 (IPv4)
     * @return String? 如 "192.168.1.5"
     */
    suspend fun getIPAddress(): String? = withContext(Dispatchers.IO) {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (!address.isLoopbackAddress && address is Inet4Address) {
                        return@withContext address.hostAddress
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        null
    }

    /**
     * 检测当前是否正在使用 VPN
     * 常用于安全合规检查或避免在 VPN 环境下执行某些业务
     */
    fun isVpnActive(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    /**
     * 检测系统是否配置了代理
     * 防范中间人攻击或协议分析
     */
    fun isProxyActive(): Boolean {
        val proxyHost = System.getProperty("http.proxyHost")
        val proxyPort = System.getProperty("http.proxyPort")
        return !proxyHost.isNullOrEmpty() && !proxyPort.isNullOrEmpty()
    }

    /**
     * 获取当前连接的 WiFi 信号强度等级 (通常为 0-4 级)
     * 适配了 Android 10+ (API 29+) 的现代化获取方式，解决了 WifiInfo.getRssi() 和 calculateSignalLevel(rssi, levels) 的过时警告
     */
    fun getWifiSignalLevel(context: Context): Int {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

        // 1. 获取当前活跃 WiFi 的 RSSI (信号强度分贝值)
        val rssi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ 推荐从 NetworkCapabilities 获取信号强度
            val capabilities = cm?.getNetworkCapabilities(cm.activeNetwork)
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                val strength = capabilities.signalStrength
                // 如果系统返回未指定强度，则默认为最低
                if (strength == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) -100 else strength
            } else {
                -100
            }
        } else {
            // 旧版本使用过时的 WifiInfo
            @Suppress("DEPRECATION")
            wifiManager?.connectionInfo?.rssi ?: -100
        }

        // 2. 计算信号等级 (0-4级)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // API 30+ 推荐使用 WifiManager 实例方法 calculateSignalLevel(rssi)
            // 它会根据硬件自动映射到最佳等级范围（通常就是 0-4）
            wifiManager?.calculateSignalLevel(rssi) ?: 0
        } else {
            // 旧版本使用静态方法并手动指定 5 个等级
            @Suppress("DEPRECATION")
            WifiManager.calculateSignalLevel(rssi, 5)
        }
    }

    /**
     * 获取当前网络分配的 DNS 服务器列表
     */
    fun getDnsServers(context: Context): List<String> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork ?: return emptyList()
        val linkProps = cm.getLinkProperties(activeNetwork) ?: return emptyList()
        return linkProps.dnsServers.map { it.hostAddress ?: "" }.filter { it.isNotEmpty() }
    }

    /**
     * 判断当前是否为公网地址 (非局域网)
     */
    suspend fun isPublicIP(ip: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val address = InetAddress.getByName(ip)
            !(address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress)
        } catch (e: Exception) {
            false
        }
    }
}
