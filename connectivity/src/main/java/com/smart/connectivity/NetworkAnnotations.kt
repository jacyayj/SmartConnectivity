package com.smart.connectivity

import androidx.annotation.Keep

/**
 * 标记该类需要开启网络自动监听逻辑。
 */
@Keep
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class SmartNetworkObserver

/**
 * 当任何网络（WiFi 或 移动数据）连接成功，且互联网校验成功（确认能上网）时回调。
 */
@Keep
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class OnAvailable

/**
 * 当设备连接上 WiFi 且互联网校验成功时回调。
 */
@Keep
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class OnWifi

/**
 * 当设备连接上移动数据且互联网校验成功时回调。
 */
@Keep
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class OnMobile

/**
 * 当网络完全断开时回调。
 */
@Keep
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class OnLost

/**
 * 当检测到当前网络环境较弱时回调。
 */
@Keep
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class OnWeak

/**
 * 校验互联网连通性结果感应。
 */
@Keep
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class OnInternetValidation

/**
 * 核心网络变更感应。仅在网络正常连接或切换时触发。
 * 
 * 使用方法示例：
 * 1. 无参：fun onNetChanged()
 * 2. 单参：fun onNetChanged(newId: Long)
 * 3. 双参：fun onNetChanged(newId: Long, oldId: Long) // 推荐：可获取切换前后的 ID
 */
@Keep
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class OnNetworkChanged
