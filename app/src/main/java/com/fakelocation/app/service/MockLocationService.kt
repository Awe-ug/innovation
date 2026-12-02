package com.fakelocation.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.fakelocation.app.model.LocationData
import com.fakelocation.app.model.RouteData
import com.fakelocation.app.model.RoutePoint
import com.fakelocation.app.utils.LocationUtils
import com.fakelocation.app.utils.NotificationHelper
import com.fakelocation.app.utils.PreferenceManager
import kotlinx.coroutines.*

/**
 * 虚拟定位前台服务
 *
 * 工作原理：
 * 1. 调用 LocationUtils.enableMockProvider() 开启模拟位置提供者
 * 2. 通过 setTestProviderLocation() 持续注入虚假位置
 * 3. 支持固定位置模式和路径回放模式
 *
 * 免 root 的关键：
 * 用户需要在开发者选项中授权本应用为"模拟位置信息应用"
 */
class MockLocationService : Service() {

    companion object {
        private const val TAG = "MockLocationService"

        // 命令类型
        const val ACTION_START = "action_start"
        const val ACTION_STOP = "action_stop"
        const val ACTION_UPDATE = "action_update"
        const val ACTION_START_ROUTE = "action_start_route"

        // 额外参数
        const val EXTRA_LATITUDE = "extra_latitude"
        const val EXTRA_LONGITUDE = "extra_longitude"
        const val EXTRA_ALTITUDE = "extra_altitude"
        const val EXTRA_ACCURACY = "extra_accuracy"
        const val EXTRA_SPEED = "extra_speed"
        const val EXTRA_BEARING = "extra_bearing"
        const val EXTRA_SIMULATE_NETWORK = "extra_simulate_network"

        // 单例实例
        @Volatile
        private var instance: MockLocationService? = null

        fun isRunning(): Boolean = instance != null

        // 启动服务
        fun start(context: Context, location: LocationData, simulateNetwork: Boolean = true) {
            val intent = Intent(context, MockLocationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_LATITUDE, location.latitude)
                putExtra(EXTRA_LONGITUDE, location.longitude)
                putExtra(EXTRA_ALTITUDE, location.altitude)
                putExtra(EXTRA_ACCURACY, location.accuracy)
                putExtra(EXTRA_SPEED, location.speed)
                putExtra(EXTRA_BEARING, location.bearing)
                putExtra(EXTRA_SIMULATE_NETWORK, simulateNetwork)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        // 停止服务
        fun stop(context: Context) {
            val intent = Intent(context, MockLocationService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private lateinit var prefs: PreferenceManager
    private var serviceScope: CoroutineScope? = null
    private var mockJob: Job? = null
    private var routeJob: Job? = null

    // 当前位置状态
    private var currentLocation: LocationData? = null
    private var isRoutePlaying = false
    private var currentRoute: RouteData? = null
    private var currentRouteIndex = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = PreferenceManager(this)
        serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        Log.d(TAG, "MockLocationService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val location = LocationData(
                    latitude = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0),
                    longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0),
                    altitude = intent.getDoubleExtra(EXTRA_ALTITUDE, 0.0),
                    accuracy = intent.getFloatExtra(EXTRA_ACCURACY, 10f),
                    speed = intent.getFloatExtra(EXTRA_SPEED, 0f),
                    bearing = intent.getFloatExtra(EXTRA_BEARING, 0f)
                )
                val simulateNetwork = intent.getBooleanExtra(EXTRA_SIMULATE_NETWORK, true)
                startMockLocation(location, simulateNetwork)
            }

            ACTION_STOP -> {
                stopMockLocation()
            }

            ACTION_UPDATE -> {
                currentLocation?.let { loc ->
                    val updated = loc.copy(
                        latitude = intent.getDoubleExtra(EXTRA_LATITUDE, loc.latitude),
                        longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, loc.longitude),
                        speed = intent.getFloatExtra(EXTRA_SPEED, loc.speed),
                        bearing = intent.getFloatExtra(EXTRA_BEARING, loc.bearing)
                    )
                    currentLocation = updated
                }
            }
        }

        return START_STICKY
    }

    /**
     * 启动模拟位置
     */
    private fun startMockLocation(location: LocationData, simulateNetwork: Boolean) {
        // 检查权限
        if (!LocationUtils.canMockLocation(this)) {
            Log.e(TAG, "No mock location permission!")
            stopSelf()
            return
        }

        // 开启前台服务通知
        val notification = NotificationHelper.buildNotification(
            this,
            "虚拟定位运行中",
            "位置: ${location.latitude.formatCoord()}, ${location.longitude.formatCoord()}"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1001, notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(1001, notification)
        }

        // 启用 mock provider
        LocationUtils.enableMockProvider(this)

        currentLocation = location
        prefs.setMockRunning(true)
        prefs.saveLastLocation(location)

        // 持续注入位置（每 200ms 一次）
        mockJob?.cancel()
        mockJob = serviceScope?.launch {
            while (isActive) {
                currentLocation?.let { loc ->
                    LocationUtils.setMockLocation(
                        this@MockLocationService,
                        loc.copy(timestamp = System.currentTimeMillis()),
                        simulateNetwork
                    )
                }
                delay(200)  // 5Hz 更新频率
            }
        }

        // 更新通知
        NotificationHelper.showNotification(
            this,
            "虚拟定位运行中",
            "位置: ${location.latitude.formatCoord()}, ${location.longitude.formatCoord()}"
        )

        Log.d(TAG, "Mock location started: ${location.latitude}, ${location.longitude}")
    }

    /**
     * 停止模拟位置
     */
    private fun stopMockLocation() {
        // 取消所有任务
        mockJob?.cancel()
        mockJob = null
        routeJob?.cancel()
        routeJob = null

        // 禁用 mock provider
        LocationUtils.disableMockProvider(this)

        // 更新状态
        isRoutePlaying = false
        currentRoute = null
        currentLocation = null
        prefs.setMockRunning(false)

        // 移除通知并停止前台服务
        NotificationHelper.hideNotification(this)
        stopForeground(STOP_FOREGROUND_REMOVE)

        Log.d(TAG, "Mock location stopped")
        stopSelf()
    }

    /**
     * 开始路径回放
     */
    fun playRoute(route: RouteData, simulateNetwork: Boolean = true) {
        if (route.points.isEmpty()) return

        isRoutePlaying = true
        currentRoute = route
        currentRouteIndex = 0

        routeJob?.cancel()
        routeJob = serviceScope?.launch {
            while (isActive && isRoutePlaying) {
                val point = route.points[currentRouteIndex]
                currentLocation = point.location

                // 发送该点的位置
                LocationUtils.setMockLocation(
                    this@MockLocationService,
                    point.location.copy(timestamp = System.currentTimeMillis()),
                    simulateNetwork
                )

                // 如果有停留时间
                if (point.stayDuration > 0) {
                    delay(point.stayDuration)
                }

                // 计算到下一个点的移动时间
                if (currentRouteIndex < route.points.size - 1) {
                    val nextPoint = route.points[currentRouteIndex + 1]
                    val distance = point.location.distanceTo(nextPoint.location)
                    val speed = point.speed.coerceAtLeast(1f)
                    val travelTime = (distance / speed * 1000).toLong().coerceAtMost(60_000L)  // 最多 1 分钟

                    // 模拟平滑移动
                    val steps = (travelTime / 100).toInt().coerceIn(10, 200)
                    val latStep = (nextPoint.location.latitude - point.location.latitude) / steps
                    val lngStep = (nextPoint.location.longitude - point.location.longitude) / steps

                    for (i in 1..steps) {
                        val interpolatedLoc = LocationData(
                            latitude = point.location.latitude + latStep * i,
                            longitude = point.location.longitude + lngStep * i,
                            altitude = point.location.altitude,
                            accuracy = point.location.accuracy,
                            speed = speed,
                            bearing = point.location.bearingTo(nextPoint.location),
                            timestamp = System.currentTimeMillis()
                        )
                        currentLocation = interpolatedLoc
                        LocationUtils.setMockLocation(
                            this@MockLocationService,
                            interpolatedLoc,
                            simulateNetwork
                        )
                        delay(100)
                    }

                    currentRouteIndex++
                } else {
                    // 到达终点
                    if (route.loop) {
                        currentRouteIndex = 0
                    } else {
                        isRoutePlaying = false
                        break
                    }
                }
            }
        }
    }

    /**
     * 获取当前位置
     */
    fun getCurrentLocation(): LocationData? = currentLocation

    override fun onDestroy() {
        stopMockLocation()
        serviceScope?.cancel()
        serviceScope = null
        instance = null
        super.onDestroy()
        Log.d(TAG, "MockLocationService destroyed")
    }
}

// 扩展函数：格式化坐标
private fun Double.formatCoord(): String = "%.6f".format(this)
