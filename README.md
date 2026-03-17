# SmartConnectivity[![](https://jitpack.io/v/jacyayj/SmartConnectivity.svg)](https://jitpack.io/#jacyayj/SmartConnectivity)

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

首先，在项目根目录的 `settings.gradle.kts` 或 `build.gradle` 中添加 JitPack 仓库：
```kotlin
repositories {
    maven { url = uri("https://jitpack.io") }
}
```

接着，在 App 模块的 `build.gradle.kts` 中添加依赖：
```kotlin
dependencies {
    implementation("com.github.jacyayj:SmartConnectivity:1.0.0")
}
```

### 2. 配置 混淆规则 (重要)

由于本库使用反射调用注解方法，**必须**在 `proguard-rules.pro` 中添加以下规则，否则在 Release 版本中功能将失效：

```proguard
# 1. 保持 Factory 类不被混淆（系统通过字符串反射实例化需要）
-keep class com.smart.connectivity.ConnectivityComponentFactory { *; }

# 2. 保持所有网络感应相关的注解类
-keepattributes *Annotation*
-keep class com.smart.connectivity.SmartNetworkObserver
-keep class com.smart.connectivity.OnWifi
-keep class com.smart.connectivity.OnMobile
-keep class com.smart.connectivity.OnLost
-keep class com.smart.connectivity.OnAvailable
-keep class com.smart.connectivity.OnWeak
-keep class com.smart.connectivity.OnInternetValidation
-keep class com.smart.connectivity.OnNetworkChanged

# 3. 保持使用了注解的类及其方法（反射分发需要）
-keep @com.smart.connectivity.SmartNetworkObserver class * {
    @com.smart.connectivity.OnAvailable <methods>;
    @com.smart.connectivity.OnWifi <methods>;
    @com.smart.connectivity.OnMobile <methods>;
    @com.smart.connectivity.OnLost <methods>;
    @com.smart.connectivity.OnNetworkChanged <methods>;
    @com.smart.connectivity.OnWeak <methods>;
    @com.smart.connectivity.OnInternetValidation <methods>;
}
```

### 3. 配置 Manifest (关键)
在 `AndroidManifest.xml` 的 `application` 标签中指定 Factory：
```xml
<application
    android:appComponentFactory="com.smart.connectivity.ConnectivityComponentFactory"
    tools:replace="android:appComponentFactory">
    
    <!-- 权限声明 -->
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.READ_PHONE_STATE" />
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

1. **混淆配置**：请务必按照上述“混淆规则”配置项目，否则反射分发将失效。
2. **Factory 冲突**：如果项目中其他第三方库也使用了 `appComponentFactory`，请通过 `tools:replace` 明确指定使用本库的 Factory。
3. **权限处理**：在 Android 10+ 上，识别具体的 4G/5G 制式需要 `READ_PHONE_STATE` 运行时权限，若无权限则自动降级显示。
4. **Service 适配**：Service 必须继承自 `LifecycleService` 才能实现自动绑定。

---
