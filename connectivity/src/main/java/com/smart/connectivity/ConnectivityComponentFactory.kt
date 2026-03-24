package com.smart.connectivity

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.app.CoreComponentFactory
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope

/**
 * 自动化注入器 (AppComponentFactory 拦截器)
 */
@SuppressLint("RestrictedApi")
class ConnectivityComponentFactory : CoreComponentFactory() {

    override fun instantiateActivity(
        cl: ClassLoader,
        className: String,
        intent: Intent?
    ): Activity {
        return super.instantiateActivity(cl, className, intent).also { activity ->
            if (activity is LifecycleOwner) {
                activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onCreate(owner: LifecycleOwner) {
                        // 1. 确保全局单例初始化
                        SmartConnectivity.init(activity)
                        
                        // 2. 处理 Activity 自动绑定
                        if (activity.javaClass.isAnnotationPresent(SmartNetworkObserver::class.java)) {
                            SmartConnectivity.bindInternal(activity, activity.lifecycleScope)
                        }
                        
                        // 3. 处理 Fragment 自动感应（适配 Navigation）
                        if (activity is FragmentActivity) {
                            registerFragmentAutoBind(activity)
                        }
                    }
                })
            }
        }
    }

    override fun instantiateService(
        cl: ClassLoader,
        className: String,
        intent: Intent?
    ): Service {
        return super.instantiateService(cl, className, intent).also { service ->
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
     * 实现 Fragment 的自动感应监听。
     * 针对 Navigation 优化：不仅监听未来创建的，还立即扫描已存在的 Fragment。
     */
    private fun registerFragmentAutoBind(activity: FragmentActivity) {
        val fm = activity.supportFragmentManager
        
        // 定义处理函数，避免代码重复
        val checkAndBind = { f: Fragment ->
            if (f.javaClass.isAnnotationPresent(SmartNetworkObserver::class.java)) {
                SmartConnectivity.bindInternal(f, f.viewLifecycleOwner.lifecycleScope)
            }
        }

        // 1. 注册监听器：处理后续动态创建或切换出来的 Fragment
        fm.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentViewCreated(
                    fm: FragmentManager,
                    f: Fragment,
                    v: View,
                    savedInstanceState: Bundle?
                ) {
                    checkAndBind(f)
                }
            }, true
        )

        // 2. 【核心修复】立即执行一次全量扫描：
        // 处理已经在 Activity 布局中静态定义或已初始化的 NavHostFragment 及其子 Fragment
        scanExistingFragments(fm, checkAndBind)
    }

    /**
     * 递归扫描当前 FragmentManager 中所有已存在的 Fragment
     */
    private fun scanExistingFragments(fm: FragmentManager, action: (Fragment) -> Unit) {
        fm.fragments.forEach { fragment ->
            if (fragment != null) {
                if (fragment.view != null) {
                    action(fragment)
                }
                // 递归检查子 FragmentManager（这步对 Navigation 嵌套至关重要）                action(fragment)
                if (fragment.isAdded) {
                    scanExistingFragments(fragment.childFragmentManager, action)
                }
            }
        }
    }
}
