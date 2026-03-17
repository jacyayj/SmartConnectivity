package com.smart.connectivity

import android.app.Activity
import android.app.Service
import android.content.Intent
import android.os.Bundle
import androidx.core.app.AppComponentFactory
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope

/**
 * 【系统拦截器】
 * 原理：Android 系统在创建任何 Activity 或 Service 实例前，都会先询问 AppComponentFactory。
 * 我们通过在 Manifest 中配置这个类，实现了对系统行为的“劫持”。
 */
class ConnectivityComponentFactory : AppComponentFactory() {

    /**
     * 当系统准备 new 一个 Activity 时触发
     */
    override fun instantiateActivityCompat(
        cl: ClassLoader,
        className: String,
        intent: Intent?
    ): Activity {
        // 先让系统正常实例化 Activity
        return super.instantiateActivityCompat(cl, className, intent).also { activity ->
            // 关键点：此时 Activity 对象刚 new 出来，Context (baseContext) 还是 null。
            // 所以我们不能直接初始化逻辑，而是通过 Lifecycle 监听 onCreate。
            if (activity is LifecycleOwner) {
                activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onCreate(owner: LifecycleOwner) {
                        // 【时机点】：此时 Activity.onCreate 正在执行，Context 已经就绪
                        
                        // 1. 自动初始化：确保全局网络监听单例已启动
                        SmartConnectivity.init(activity)
                        
                        // 2. 自动绑定：检查类上是否有 @SmartNetworkObserver 注解，有则开启分发
                        if (activity.javaClass.isAnnotationPresent(SmartNetworkObserver::class.java)) {
                            SmartConnectivity.bindInternal(activity, activity.lifecycleScope)
                        }
                        
                        // 3. 自动递归：如果是 FragmentActivity，则继续监听其内部的 Fragment
                        if (activity is FragmentActivity) {
                            registerFragmentAutoBind(activity)
                        }
                    }
                })
            }
        }
    }

    /**
     * 当系统准备启动一个 Service 时触发
     */
    override fun instantiateServiceCompat(
        cl: ClassLoader,
        className: String,
        intent: Intent?
    ): Service {
        return super.instantiateServiceCompat(cl, className, intent).also { service ->
            // 要求必须是 LifecycleService，才能自动绑定生命周期
            if (service is LifecycleService) {
                service.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onCreate(owner: LifecycleOwner) {
                        SmartConnectivity.init(service)
                        if (service.javaClass.isAnnotationPresent(SmartNetworkObserver::class.java)) {
                            SmartConnectivity.bindInternal(service, service.lifecycleScope)
                        }
                    }
                })
            }
        }
    }

    /**
     * 利用 FragmentManager 的回调，实现对 Fragment 的零代码注入
     */
    private fun registerFragmentAutoBind(activity: FragmentActivity) {
        activity.supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentCreated(fm: FragmentManager, f: Fragment, s: Bundle?) {
                    // 只要 Fragment 有注解，就在其创建时自动绑定
                    if (f.javaClass.isAnnotationPresent(SmartNetworkObserver::class.java)) {
                        SmartConnectivity.bindInternal(f, f.lifecycleScope)
                    }
                }
            }, true // recursive = true 确保嵌套 Fragment 也能被感应
        )
    }
}
