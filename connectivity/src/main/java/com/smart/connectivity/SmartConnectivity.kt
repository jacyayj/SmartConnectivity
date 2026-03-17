package com.smart.connectivity

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * 【第二步：核心分发引擎】
 * 职责：负责全局网络状态的管理、反射缓存、以及向各个组件分发事件。
 */
object SmartConnectivity {
    private const val TAG = "SmartConnectivity"
    
    private var isInitialized = false

    @SuppressLint("StaticFieldLeak")
    private var observer: NetworkConnectivityObserver? = null
    
    // 记录上一时刻的网络 ID，用于给业务层返回 (newId, oldId)
    private var lastNetworkId: Long = -1L

    /**
     * 【性能优化：方法缓存】
     * 为了避免每次网络变化都去反射扫描 Activity，我们将扫描结果存入这个 ConcurrentHashMap。
     * key: 类名 (如 MainActivity), value: 该类中所有带网络注解的方法列表。
     */
    private val methodCache = ConcurrentHashMap<Class<*>, List<MethodInfo>>()

    /**
     * 【核心：响应式流】
     * 采用 Kotlin Flow 存储状态。
     * 优化点：使用了 SharingStarted.WhileSubscribed(5000)。
     * 作用：当 App 没有任何 Activity/Service 在监听时，5秒后自动关闭底层网络探测逻辑，极致省电。
     */
    private lateinit var _status: StateFlow<NetworkStatus>
    val status: StateFlow<NetworkStatus> get() = _status

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /**
     * 初始化：由 Factory 在 Activity 创建时自动调用。
     */
    fun init(context: Context) {
        if (isInitialized) return
        
        // 强制使用 ApplicationContext，防止持有 Activity 导致的内存泄漏
        val app = context.applicationContext as Application
        val obs = NetworkConnectivityObserver(app)
        observer = obs

        // 将底层数据源冷流转为全局热流
        _status = obs.status.stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = NetworkStatus.Idle
        )
        
        isInitialized = true
    }

    /**
     * 绑定目标组件：由 Factory 自动触发。
     */
    internal fun bindInternal(target: Any, lifecycleScope: CoroutineScope) {
        val clazz = target.javaClass
        
        // 1. 检查缓存中是否已有该类的方法信息，没有则通过反射扫描一次
        val annotatedMethods = methodCache.getOrPut(clazz) {
            clazz.declaredMethods.mapNotNull { method ->
                val annotations = mutableListOf<Class<out Annotation>>()
                // 扫描所有已定义的注解并存入列表
                if (method.isAnnotationPresent(OnAvailable::class.java)) annotations.add(OnAvailable::class.java)
                if (method.isAnnotationPresent(OnWifi::class.java)) annotations.add(OnWifi::class.java)
                if (method.isAnnotationPresent(OnMobile::class.java)) annotations.add(OnMobile::class.java)
                if (method.isAnnotationPresent(OnLost::class.java)) annotations.add(OnLost::class.java)
                if (method.isAnnotationPresent(OnNetworkChanged::class.java)) annotations.add(OnNetworkChanged::class.java)
                if (method.isAnnotationPresent(OnWeak::class.java)) annotations.add(OnWeak::class.java)
                if (method.isAnnotationPresent(OnInternetValidation::class.java)) annotations.add(OnInternetValidation::class.java)

                if (annotations.isNotEmpty()) {
                    method.isAccessible = true // 允许调用私有方法
                    MethodInfo(method, annotations)
                } else null
            }
        }

        // 2. 开启协程订阅全局状态流，并在回调中派发事件
        lifecycleScope.launch {
            status.collect { status ->
                dispatch(target, annotatedMethods, status)
            }
        }
    }

    /**
     * 分发逻辑：决定哪些注解应该在此时被触发
     */
    private fun dispatch(target: Any, methods: List<MethodInfo>, status: NetworkStatus) {
        when (status) {
            is NetworkStatus.Idle -> { /* 初始态不处理 */ }
            
            is NetworkStatus.Offline -> {
                // 网络彻底消失：只触发 @OnLost
                methods.forEach { info ->
                    if (info.annotations.contains(OnLost::class.java)) safeInvoke(info.method, target)
                }
                lastNetworkId = -1L // 重置旧 ID
            }
            
            is NetworkStatus.Connected -> {
                val currentId = status.networkId
                methods.forEach { info ->
                    val method = info.method
                    
                    // A. 处理网络变更 @OnNetworkChanged（不论是 4G 变 5G 还是 WiFi 变移动网）
                    if (info.annotations.contains(OnNetworkChanged::class.java)) {
                        when (method.parameterTypes.size) {
                            0 -> safeInvoke(method, target)
                            1 -> safeInvoke(method, target, currentId)
                            2 -> safeInvoke(method, target, currentId, lastNetworkId)
                        }
                    }

                    // B. 处理就绪感应 @OnAvailable（只要能上网就触发）
                    if (status.isInternetValid && info.annotations.contains(OnAvailable::class.java)) {
                        safeInvoke(method, target)
                    }

                    // C. 处理物理介质详细回调 (WiFi/Mobile)
                    if (status.isInternetValid) {
                        if (status.type == ConnectionType.WIFI && info.annotations.contains(OnWifi::class.java)) safeInvoke(method, target)
                        if (status.type == ConnectionType.MOBILE && info.annotations.contains(OnMobile::class.java)) safeInvoke(method, target)
                    }

                    // D. 处理弱网感应
                    if (status.isWeak && info.annotations.contains(OnWeak::class.java)) safeInvoke(method, target)
                }
                lastNetworkId = currentId // 更新旧 ID
            }
        }
    }

    private fun safeInvoke(method: Method, target: Any, vararg args: Any) {
        try {
            method.invoke(target, *args)
        } catch (e: Exception) {
            Log.e(TAG, "Invoke method ${method.name} error: ${e.message}")
        }
    }

    private data class MethodInfo(
        val method: Method,
        val annotations: List<Class<out Annotation>>
    )
}
