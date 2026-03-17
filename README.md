# SmartConnectivity

SmartConnectivity 是一款针对 Android 平台设计的**全自动化、零侵入式**网络监听库。它利用 `AppComponentFactory` 黑科技实现了无需在 `Application` 或 `Activity` 中编写任何初始化代码，仅通过注解即可精准感应网络状态变化。

## 🌟 核心特性

- **🚀 零代码侵入**：无需 `init`，无需 `register/unregister`。
- **🤖 组件全覆盖**：支持在 `Activity`、`Fragment`、`Service` 中直接使用。
- **🔍 深度状态感应**：不仅能判断连接状态，还能识别 **2G/3G/4G/5G** 及 **真假 WiFi**（互联网连通性校验）。
- **📉 弱网识别**：自动估算链路带宽，支持弱网环境回调。
- **♻️ 生命周期安全**：基于 Jetpack Lifecycle，在组件销毁时自动停止分发，杜绝内存泄漏。

---

## 🛠 原理简述

本库的核心在于 **`AppComponentFactory`** 拦截机制：
1. **自动初始化**：在系统实例化 Activity/Service 的瞬间进行拦截，利用 `DefaultLifecycleObserver` 在组件 `onCreate`（Context 挂载后）时自动完成全局单例初始化。
2. **自动绑定**：通过反射扫描类中的注解，并将该组件与全局 `StateFlow` 状态流进行绑定。
3. **精准分发**：底层使用 `ConnectivityManager.NetworkCallback` 配合 `Socket Ping` 校验，排除无法上网的“虚假网络”。

---

## 📦 安装配置

### 1. 添加依赖
在 `build.gradle` 中引用（请确保已添加 `androidx.lifecycle` 相关依赖）：
```kotlin
implementation(project(":connectivity"))
```

### 2. 配置 Manifest (关键)
在 `AndroidManifest.xml` 的 `application` 标签中指定 Factory：
```xml
<application
    android:appComponentFactory="com.smart.connectivity.ConnectivityComponentFactory"
    tools:replace="android:appComponentFactory">
    
    <!-- 权限声明 -->
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.READ_PHONE_STATE" /> <!-- 用于精准识别 4G/5G -->
</application>
```

---

## 📝 快速上手

只需要在类上添加 `@SmartNetworkObserver`，在方法上添加对应的状态注解：

### Activity / Fragment 示例
```kotlin
@SmartNetworkObserver
class MainActivity : FragmentActivity() {

    // 1. 网络完全就绪（已连接且能上网）
    @OnAvailable
    fun onNetAvailable() {
        // 执行网络请求...
    }

    // 2. 只有 WiFi 且能上网时触发
    @OnWifi
    fun onWifiConnected() {
        Log.d("Net", "WiFi 已就绪")
    }

    // 3. 网络变更感应（支持新旧 ID 对比）
    @OnNetworkChanged
    fun onNetChanged(newId: Long, oldId: Long) {
        val status = SmartConnectivity.status.value // 获取详细状态
        if (status is NetworkStatus.Connected) {
            Log.d("Net", "从旧网络 $oldId 切换到新网络 ${status.typeName}")
        }
    }

    // 4. 断网提醒
    @OnLost
    fun onDisconnected() {
        Toast.makeText(this, "网络已断开", Toast.LENGTH_SHORT).show()
    }
}
```

---

## 🔍 注解触发逻辑说明

| 注解 | 触发时机 | 参数支持 |
| :--- | :--- | :--- |
| **`@OnAvailable`** | **最常用**。网络已连接且**确认可访问互联网**（Ping 成功）时触发。 | 无参 |
| **`@OnWifi`** | 连接到 WiFi 且**确认可访问互联网**时触发。 | 无参 |
| **`@OnMobile`** | 连接到移动网络（2G-5G）且**确认可访问互联网**时触发。 | 无参 |
| **`@OnLost`** | 网络完全断开（飞行模式、关闭数据/WiFi）时触发。 | 无参 |
| **`@OnNetworkChanged`** | 网络发生变更（如 WiFi 变 5G）时触发。**断网不触发**。 | 无参、`(newId)`、`(newId, oldId)` |
| **`@OnWeak`** | 检测到当前网络下行带宽低于 2Mbps 时触发。 | 无参 |
| **`@OnInternetValidation`**| 互联网连通性校验结果返回时触发。 | `(isValid: Boolean)` |

---

## 📊 数据模型

### NetworkStatus (密封类)
- `Idle`: 初始空闲状态。
- `Offline`: 离线状态。
- `Connected`: 连通状态，包含以下属性：
  - `networkId`: 系统网络句柄。
  - `type`: `WIFI`, `MOBILE`, `ETHERNET`。
  - `typeName`: 详细制式，如 `"5G"`, `"4G"`, `"WiFi"`。
  - `isInternetValid`: 真实联网能力。
  - `isWeak`: 弱网标记。

---

## ⚠️ 注意事项

1. **混淆配置**：库内部已通过 `@Keep` 标记注解类，但如果开启了严苛混淆，请确保不要混淆被注解的方法。
2. **Factory 冲突**：如果项目中其他第三方库也使用了 `appComponentFactory`，可能会导致合并冲突。建议手动创建一个 Factory 并继承本库的 Factory。
3. **权限处理**：在 Android 10+ 上，识别具体的 4G/5G 制式需要 `READ_PHONE_STATE` 运行时权限，若无权限则统一显示为 `"Mobile"`。
4. **Service 适配**：Service 必须继承自 `LifecycleService` 才能实现自动绑定。

---
