package com.smart.connectivity

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment

/**
 * 演示 Fragment 零代码监听：只需注解，无需显式注册
 */
@SmartNetworkObserver
class TestFragment : Fragment() {

    // 记录上一次的状态用于对比
    private var lastStatus: NetworkStatus = NetworkStatus.Idle

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return TextView(requireContext()).apply {
            text = "Fragment 自动感应测试中..."
            textSize = 18f
        }
    }

    /**
     * 网络就绪回调（只要能上网就会触发，不论 WiFi 还是移动数据）
     */
    @OnAvailable
    fun onNetReady() {
        Log.i("SmartNet_Fragment", "网络就绪，可以进行业务请求了")
    }

    /**
     * 核心变更感应：在这里可以判断具体的切换逻辑 (如 WiFi -> 5G)
     */
    @OnNetworkChanged
    fun onNetChanged(newId: Long, oldId: Long) {
        // 获取当前最新状态
        val currentStatus = SmartConnectivity.status.value
        
        if (currentStatus is NetworkStatus.Connected) {
            // 只有当有上一次状态记录时才进行对比
            if (lastStatus is NetworkStatus.Connected) {
                val prev = lastStatus as NetworkStatus.Connected
                
                // 1. 判断 WiFi 切换到 移动网络
                if (prev.type == ConnectionType.WIFI && currentStatus.type == ConnectionType.MOBILE) {
                    Toast.makeText(context, "检测到：已从 WiFi 切换到移动网络(${currentStatus.typeName})", Toast.LENGTH_LONG).show()
                }

                // 2. 判断网络制式升级 (如 4G -> 5G)
                if (prev.typeName != currentStatus.typeName) {
                    Log.d("SmartNet_Fragment", "网络制式变化: ${prev.typeName} -> ${currentStatus.typeName}")
                    if (currentStatus.typeName == "5G") {
                        Toast.makeText(context, "冲浪起飞！已进入 5G 覆盖区", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        
        // 记得更新本地状态记录
        lastStatus = currentStatus
        Log.d("SmartNet_Fragment", "当前网络 ID: $newId (旧 ID: $oldId)")
    }

    @OnLost
    fun onNetLost() {
        Log.e("SmartNet_Fragment", "网络已完全断开")
        Toast.makeText(context, "当前无网络连接", Toast.LENGTH_SHORT).show()
        lastStatus = NetworkStatus.Offline
    }
}
