package com.smart.connectivity

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import java.net.InetSocketAddress
import java.net.Socket

/**
 * 底层网络状态观察者
 * 
 * 职责：
 * 1. 采用回调流 (callbackFlow) 封装系统网络事件。
 * 2. 自动处理高版本权限降级与 API 适配。
 * 3. 包含功耗优化逻辑，避免冗余的 Ping 校验。
 */
class NetworkConnectivityObserver(context: Context) {

    // 仅持有 ApplicationContext，确保内存安全
    private val appContext = context.applicationContext
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    // 用于功耗优化的状态记录
    private var lastValidatedNetwork: Long = -1L
    private var lastInternetState: Boolean = false

    /**
     * 实时网络状态流
     */
    val status: Flow<NetworkStatus> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                checkAndUpdate(network)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                checkAndUpdate(network, caps)
            }

            override fun onLost(network: Network) {
                // 网络丢失时重置状态记录
                lastValidatedNetwork = -1L
                launch { send(NetworkStatus.Offline) }
            }
        }

        // 仅请求具有 Internet 访问能力的通路
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        connectivityManager.registerNetworkCallback(request, callback)

        // 触发初始状态同步
        connectivityManager.activeNetwork?.let { checkAndUpdate(it) } 
            ?: launch { send(NetworkStatus.Offline) }

        // 当 Flow 订阅者全部离开且 WhileSubscribed 超时后，系统将自动触发此注销逻辑
        awaitClose { 
            connectivityManager.unregisterNetworkCallback(callback) 
        }
    }
    .distinctUntilChanged()
    .flowOn(Dispatchers.IO)

    /**
     * 更新网络状态并执行连通性校验
     */
    private fun ProducerScope<NetworkStatus>.checkAndUpdate(
        network: Network,
        caps: NetworkCapabilities? = null
    ) {
        launch {
            val capabilities = caps ?: connectivityManager.getNetworkCapabilities(network)
            val networkId = network.getNetworkHandle()

            var typeName = "Unknown"
            val type = when {
                capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> {
                    typeName = "WiFi"
                    ConnectionType.WIFI
                }
                capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> {
                    typeName = getMobileTypeName()
                    ConnectionType.MOBILE
                }
                capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> {
                    typeName = "Ethernet"
                    ConnectionType.ETHERNET
                }
                else -> ConnectionType.UNKNOWN
            }

            // 弱网检测
            val isWeak = (capabilities?.linkDownstreamBandwidthKbps ?: 0) < 2000

            // 【功耗优化】仅在物理链路变化或先前校验失败时执行 Ping 操作
            val hasInternet = if (networkId == lastValidatedNetwork && lastInternetState) {
                true
            } else {
                validateInternet().also {
                    lastValidatedNetwork = networkId
                    lastInternetState = it
                }
            }

            send(NetworkStatus.Connected(
                networkId = networkId,
                type = type,
                typeName = typeName,
                isInternetValid = hasInternet,
                isWeak = isWeak
            ))
        }
    }

    /**
     * 安全地获取移动网络制式名称
     */
    private fun getMobileTypeName(): String {
        // 权限自检
        val hasPermission = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) return "Mobile"

        val telephonyManager = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return "Mobile"

        return try {
            val networkType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                telephonyManager.dataNetworkType
            } else {
                @Suppress("DEPRECATION")
                telephonyManager.networkType
            }

            when (networkType) {
                TelephonyManager.NETWORK_TYPE_LTE -> "4G"
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_HSPAP -> "3G"
                TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_EDGE -> "2G"
                else -> "Mobile"
            }
        } catch (e: Exception) {
            "Mobile"
        }
    }

    /**
     * 互联网连通性深度校验
     */
    private suspend fun validateInternet(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("223.5.5.5", 53), 1500)
                true
            }
        }.getOrDefault(false)
    }
}
