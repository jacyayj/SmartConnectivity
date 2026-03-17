package com.smart.connectivity

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commit
import com.smart.connectivity.ui.theme.SmartConnectivityTheme

/**
 * 演示 Activity 零代码监听：只需注解，无需在 onCreate 调用任何注册代码
 */
@SmartNetworkObserver
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 启动 Service：Service 同样支持零代码注解监听
        startService(Intent(this, NetworkService::class.java))

        setContent {
            SmartConnectivityTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "SmartConnectivity 100% 零侵入测试\n\n1. Activity 零代码感应\n2. Service 零代码感应\n3. Fragment 零代码感应\n\n请切换网络并查看 Logcat 日志",
                            modifier = Modifier.padding(16.dp)
                        )
                        
                        // 在 Compose 中嵌入 Fragment 容器
                        FragmentContainer(modifier = Modifier.size(200.dp, 100.dp))
                    }
                }
            }
        }
    }

    @Composable
    fun FragmentContainer(modifier: Modifier = Modifier) {
        AndroidView(
            factory = { context ->
                FragmentContainerView(context).apply {
                    id = R.id.fragment_container_view
                    // 在 View 创建后立即添加 Fragment，确保 ID 已存在
                    val fragmentManager = (context as FragmentActivity).supportFragmentManager
                    if (fragmentManager.findFragmentById(id) == null) {
                        fragmentManager.commit {
                            setReorderingAllowed(true)
                            add(id, TestFragment())
                        }
                    }
                }
            },
            modifier = modifier
        )
    }

    @OnAvailable
    fun OnAvailable(){
        Log.d("SmartNet_Activity", "Activity 感知：Network 已连接")
    }

    @OnWifi
    fun testWifiInActivity() {
        Log.d("SmartNet_Activity", "Activity 感知：WiFi 已连接")
        Toast.makeText(this, "Activity 感知：WiFi 已连接", Toast.LENGTH_SHORT).show()
    }

    @OnLost
    fun testLostInActivity() {
        Log.e("SmartNet_Activity", "Activity 感知：网络已断开")
        Toast.makeText(this, "Activity 感知：网络已断开", Toast.LENGTH_SHORT).show()
    }

    @OnNetworkChanged
    fun onChange(){
        Log.e("SmartNet_Activity", "Activity 感知：网络已变化")
    }
}
