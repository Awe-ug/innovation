package com.fakelocation.app.utils

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.fakelocation.app.model.LocationData

/**
 * 位置工具类 - 处理所有与系统定位 API 相关的操作
 *
 * 核心原理：
 * Android 系统提供了 LocationManager.setTestProviderLocation() 方法，
 * 允许通过开发者选项授权的应用向系统注入虚假的位置信息。
 * 这就是免 root 实现虚拟定位的核心机制。
 */
object LocationUtils {

    private const val TAG = "LocationUtils"

    // 模拟位置提供者名称
    private const val GPS_PROVIDER = LocationManager.GPS_PROVIDER
    private const val NETWORK_PROVIDER = LocationManager.NETWORK_PROVIDER

    /**
     * 检查应用是否有模拟位置权限
     * 用户需要在：设置 -> 开发者选项 -> 模拟位置信息应用 中选择本应用
     */
    fun canMockLocation(context: Context): Boolean {
        return try {
            // Android 12 (API 31) 及以上的检查方式
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                // 尝试获取 mock location provider
                locationManager.getProvider(GPS_PROVIDER)
                return Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ALLOW_MOCK_LOCATION
                ) != "0" || isMockApp(context)
            } else {
                // Android 11 及以下
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ALLOW_MOCK_LOCATION
                ) != "0" || isMockApp(context)
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 检查当前应用是否被设置为模拟位置应用
     */
    private fun isMockApp(context: Context): Boolean {
        return try {
            val mockLocationApp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+ 使用新的设置项
                Settings.Secure.getString(
                    context.contentResolver,
                    "mock_location_app" // Settings.Secure.MOCK_LOCATION_APP
                )
            } else {
                // Android 11 及以下
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ALLOW_MOCK_LOCATION
                )
            }
            mockLocationApp == context.packageName
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 检查是否有定位权限
     */
    fun hasLocationPermission(context: Context): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineLocation || coarseLocation
    }

    /**
     * 开启模拟位置提供者
     * 必须在设置测试位置之前调用
     */
    fun enableMockProvider(context: Context) {
        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            // 为 GPS_PROVIDER 创建 mock provider
            try {
                locationManager.addTestProvider(
                    GPS_PROVIDER,
                    false,  // requiresNetwork
                    false,  // requiresSatellite
                    false,  // requiresCell
                    false,  // hasMonetaryCost
                    true,   // supportsAltitude
                    true,   // supportsSpeed
                    true,   // supportsBearing
                    android.location.Criteria.POWER_LOW,
                    android.location.Criteria.ACCURACY_FINE
                )
            } catch (e: IllegalArgumentException) {
                // Provider 已经存在，忽略
            }

            // 为 NETWORK_PROVIDER 创建 mock provider
            try {
                locationManager.addTestProvider(
                    NETWORK_PROVIDER,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    android.location.Criteria.POWER_LOW,
                    android.location.Criteria.ACCURACY_COARSE
                )
            } catch (e: IllegalArgumentException) {
                // Provider 已经存在，忽略
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to enable mock provider", e)
        }
    }

    /**
     * 关闭模拟位置提供者
     */
    fun disableMockProvider(context: Context) {
        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            try {
                locationManager.removeTestProvider(GPS_PROVIDER)
            } catch (_: Exception) {}

            try {
                locationManager.removeTestProvider(NETWORK_PROVIDER)
            } catch (_: Exception) {}
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to disable mock provider", e)
        }
    }

    /**
     * 设置模拟位置 - 核心方法！
     * 将虚假的位置信息注入到系统中
     */
    fun setMockLocation(
        context: Context,
        locationData: LocationData,
        simulateNetwork: Boolean = true
    ) {
        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            // 创建 Location 对象
            val gpsLocation = Location(GPS_PROVIDER).apply {
                latitude = locationData.latitude
                longitude = locationData.longitude
                altitude = locationData.altitude
                accuracy = locationData.accuracy
                speed = locationData.speed
                bearing = locationData.bearing
                time = locationData.timestamp
                elapsedRealtimeNanos = System.nanoTime()
            }

            // 设置 GPS 位置
            locationManager.setTestProviderLocation(GPS_PROVIDER, gpsLocation)

            // 同时设置网络位置（可选，某些 App 会使用网络定位）
            if (simulateNetwork) {
                val networkLocation = Location(NETWORK_PROVIDER).apply {
                    latitude = locationData.latitude
                    longitude = locationData.longitude
                    altitude = locationData.altitude
                    accuracy = locationData.accuracy * 1.5f  // 网络定位精度略低
                    speed = locationData.speed
                    bearing = locationData.bearing
                    time = locationData.timestamp
                    elapsedRealtimeNanos = System.nanoTime()
                }
                locationManager.setTestProviderLocation(NETWORK_PROVIDER, networkLocation)
            }

            android.util.Log.d(TAG, "Mock location set: ${locationData.latitude}, ${locationData.longitude}")
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to set mock location", e)
        }
    }

    /**
     * 获取当前真实位置（用于参考）
     */
    fun getRealLocation(context: Context): LocationData? {
        if (!hasLocationPermission(context)) return null

        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            // 获取最后已知位置
            val lastKnownLocation = locationManager.getLastKnownLocation(GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(NETWORK_PROVIDER)

            return lastKnownLocation?.let {
                LocationData(
                    latitude = it.latitude,
                    longitude = it.longitude,
                    altitude = it.altitude,
                    accuracy = it.accuracy,
                    speed = it.speed,
                    bearing = it.bearing,
                    timestamp = it.time
                )
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to get real location", e)
            return null
        }
    }

    /**
     * 打开开发者设置页面
     */
    fun openDeveloperOptions(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * 打开模拟位置设置页面
     */
    fun openMockLocationSettings(context: Context) {
        try {
            // 直接尝试打开开发者选项
            openDeveloperOptions(context)
        } catch (e: Exception) {
            // 如果失败，尝试通用设置
            val intent = Intent(Settings.ACTION_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * 打开定位权限设置页面
     */
    fun openLocationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
