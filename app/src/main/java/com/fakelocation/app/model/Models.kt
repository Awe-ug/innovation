package com.fakelocation.app.model

/**
 * 位置数据模型
 */
data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val accuracy: Float = 10f,
    val speed: Float = 0f,
    val bearing: Float = 0f,
    val timestamp: Long = System.currentTimeMillis(),
    val address: String = "",
    val name: String = ""
) {
    /**
     * 计算到另一个位置的距离（米）
     */
    fun distanceTo(other: LocationData): Float {
        val results = FloatArray(1)
        android.location.Location.distanceBetween(
            this.latitude, this.longitude,
            other.latitude, other.longitude,
            results
        )
        return results[0]
    }

    /**
     * 计算到另一个位置的方位角（度）
     */
    fun bearingTo(other: LocationData): Float {
        val results = FloatArray(2)
        android.location.Location.bearingBetween(
            this.latitude, this.longitude,
            other.latitude, other.longitude,
            results
        )
        return results[0]
    }
}

/**
 * 路径点数据
 */
data class RoutePoint(
    val location: LocationData,
    val speed: Float = 10f,  // m/s，默认步行速度
    val stayDuration: Long = 0  // 停留时间（毫秒）
)

/**
 * 路径数据
 */
data class RouteData(
    val name: String,
    val points: List<RoutePoint>,
    val loop: Boolean = false  // 是否循环播放
) {
    val totalDistance: Float
        get() {
            var total = 0f
            for (i in 0 until points.size - 1) {
                total += points[i].location.distanceTo(points[i + 1].location)
            }
            return total
        }

    val estimatedDuration: Long
        get() {
            var duration = 0L
            for (i in 0 until points.size - 1) {
                val distance = points[i].location.distanceTo(points[i + 1].location)
                val speed = points[i].speed.coerceAtLeast(1f)
                duration += (distance / speed * 1000).toLong()
                duration += points[i].stayDuration
            }
            duration += points.lastOrNull()?.stayDuration ?: 0L
            return duration
        }
}

/**
 * 应用设置
 */
data class AppSettings(
    val defaultSpeed: Float = 10f,  // m/s
    val defaultAccuracy: Float = 10f,  // 米
    val autoStartOnBoot: Boolean = false,
    val showNotification: Boolean = true,
    val joystickSize: Int = 100,
    val joystickOpacity: Int = 180,
    val simulateNetworkLocation: Boolean = true  // 是否同时模拟网络定位
)
