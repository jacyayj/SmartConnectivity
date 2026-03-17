package com.smart.connectivity

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

/**
 * 现代的网络观察者 DSL 封装
 */
class ConnectivityDsl {
    internal var onWifiAction: (() -> Unit)? = null
    internal var onMobileAction: (() -> Unit)? = null
    internal var onLostAction: (() -> Unit)? = null
    internal var onWeakAction: (() -> Unit)? = null
    internal var onInternetValidAction: ((Boolean) -> Unit)? = null
    internal var onNetworkChangedAction: ((Long) -> Unit)? = null

    /** WiFi 已连接（且互联网可用） */
    fun onWifi(action: () -> Unit) { onWifiAction = action }
    
    /** 移动数据已连接 */
    fun onMobile(action: () -> Unit) { onMobileAction = action }
    
    /** 离线/断网 */
    fun onLost(action: () -> Unit) { onLostAction = action }
    
    /** 检测到弱网 */
    fun onWeak(action: () -> Unit) { onWeakAction = action }
    
    /** 互联网有效性验证结果 */
    fun onInternetValidation(action: (Boolean) -> Unit) { onInternetValidAction = action }

    /** 网络实例 ID 变化 */
    fun onNetworkChanged(action: (Long) -> Unit) { onNetworkChangedAction = action }
}

/**
 * 核心扩展函数：支持生命周期自动感应的 DSL 监听
 */
fun LifecycleOwner.observeNetwork(block: ConnectivityDsl.() -> Unit) {
    val dsl = ConnectivityDsl().apply(block)
    
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            SmartConnectivity.status.collect { status ->
                when (status) {
                    is NetworkStatus.Offline -> dsl.onLostAction?.invoke()
                    is NetworkStatus.Connected -> {
                        // 触发 ID 变更
                        dsl.onNetworkChangedAction?.invoke(status.networkId)
                        
                        // 触发弱网感应
                        if (status.isWeak) dsl.onWeakAction?.invoke()

                        // 触发类型回调
                        when (status.type) {
                            ConnectionType.WIFI -> if (status.isInternetValid) dsl.onWifiAction?.invoke()
                            ConnectionType.MOBILE -> dsl.onMobileAction?.invoke()
                            else -> {}
                        }
                        
                        // 触发互联网校验结果
                        dsl.onInternetValidAction?.invoke(status.isInternetValid)
                    }
                    else -> {}
                }
            }
        }
    }
}
