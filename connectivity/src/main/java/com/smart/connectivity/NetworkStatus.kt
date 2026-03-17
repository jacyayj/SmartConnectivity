package com.smart.connectivity

/**
 * 具体的网络连接物理介质类型
 */
enum class ConnectionType {
    WIFI,       // 无线局域网
    MOBILE,     // 移动数据 (4G/5G)
    ETHERNET,   // 以太网 (有线连接)
    UNKNOWN     // 其他或未知类型
}

/**
 * 全面的网络状态模型
 */
sealed class NetworkStatus {
    object Idle : NetworkStatus()
    object Offline : NetworkStatus()

    /**
     * 已连接状态
     * @property typeName 详细制式名称，如 "WiFi", "2G", "3G", "4G", "5G"
     */
    data class Connected(
        val networkId: Long,
        val type: ConnectionType,
        val typeName: String,
        val isInternetValid: Boolean,
        val isWeak: Boolean
    ) : NetworkStatus()
}
