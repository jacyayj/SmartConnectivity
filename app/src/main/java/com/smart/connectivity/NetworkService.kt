package com.smart.connectivity

import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.lifecycle.LifecycleService

/**
 * 演示 Service 零代码监听：不写一行注册代码，仅靠类名上的注解
 */
@SmartNetworkObserver
class NetworkService : LifecycleService() {

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    override fun onCreate() {
        super.onCreate()
        Log.d("SmartNet_Service", "Service 已启动")
    }

    @OnWifi
    fun onConnected() {
        Log.d("SmartNet_Service", "Service 感知：WiFi 已连接且可上网")
    }

    @OnInternetValidation
    fun onCheck(isValid: Boolean) {
        if (!isValid) Log.w("SmartNet_Service", "Service 感知：网络已连，但互联网不通")
    }

    @OnLost
    fun testLostInService() {
        Log.e("SmartNet_Service", "Service 感知：网络已断开")
    }
}
