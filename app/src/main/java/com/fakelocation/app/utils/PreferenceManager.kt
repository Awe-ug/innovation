package com.fakelocation.app.utils

import android.content.Context
import android.content.SharedPreferences
import com.fakelocation.app.model.AppSettings
import com.fakelocation.app.model.LocationData
import org.json.JSONArray
import org.json.JSONObject

/**
 * 偏好设置工具类 - 使用 SharedPreferences 持久化存储
 */
class PreferenceManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )

    companion object {
        private const val PREFS_NAME = "fake_location_prefs"
        private const val KEY_LAST_LOCATION = "last_location"
        private const val KEY_HISTORY = "location_history"
        private const val KEY_SETTINGS = "app_settings"
        private const val KEY_IS_RUNNING = "is_mock_running"
    }

    // ========== 最后使用的位置 ==========

    fun saveLastLocation(location: LocationData) {
        val json = location.toJson()
        prefs.edit().putString(KEY_LAST_LOCATION, json).apply()
    }

    fun getLastLocation(): LocationData? {
        val json = prefs.getString(KEY_LAST_LOCATION, null) ?: return null
        return try {
            LocationData.fromJson(json)
        } catch (e: Exception) {
            null
        }
    }

    // ========== 历史记录 ==========

    fun addToHistory(location: LocationData) {
        val history = getHistory().toMutableList()

        // 避免重复添加相同位置
        if (history.none {
                it.latitude == location.latitude && it.longitude == location.longitude
            }) {
            val locationWithTimestamp = location.copy(timestamp = System.currentTimeMillis())
            history.add(0, locationWithTimestamp)

            // 限制历史记录数量
            if (history.size > 50) {
                history.removeAt(history.size - 1)
            }

            saveHistory(history)
        }
    }

    fun getHistory(): List<LocationData> {
        val json = prefs.getString(KEY_HISTORY, "[]") ?: return emptyList()
        return try {
            val jsonArray = JSONArray(json)
            val list = mutableListOf<LocationData>()
            for (i in 0 until jsonArray.length()) {
                list.add(LocationData.fromJson(jsonArray.getJSONObject(i).toString()))
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveHistory(history: List<LocationData>) {
        val jsonArray = JSONArray()
        history.forEach { jsonArray.put(JSONObject(it.toJson())) }
        prefs.edit().putString(KEY_HISTORY, jsonArray.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    // ========== 应用设置 ==========

    fun saveSettings(settings: AppSettings) {
        val json = JSONObject().apply {
            put("defaultSpeed", settings.defaultSpeed)
            put("defaultAccuracy", settings.defaultAccuracy)
            put("autoStartOnBoot", settings.autoStartOnBoot)
            put("showNotification", settings.showNotification)
            put("joystickSize", settings.joystickSize)
            put("joystickOpacity", settings.joystickOpacity)
            put("simulateNetworkLocation", settings.simulateNetworkLocation)
        }
        prefs.edit().putString(KEY_SETTINGS, json.toString()).apply()
    }

    fun getSettings(): AppSettings {
        val json = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return try {
            val obj = JSONObject(json)
            AppSettings(
                defaultSpeed = obj.optDouble("defaultSpeed", 10.0).toFloat(),
                defaultAccuracy = obj.optDouble("defaultAccuracy", 10.0).toFloat(),
                autoStartOnBoot = obj.optBoolean("autoStartOnBoot", false),
                showNotification = obj.optBoolean("showNotification", true),
                joystickSize = obj.optInt("joystickSize", 100),
                joystickOpacity = obj.optInt("joystickOpacity", 180),
                simulateNetworkLocation = obj.optBoolean("simulateNetworkLocation", true)
            )
        } catch (e: Exception) {
            AppSettings()
        }
    }

    // ========== 运行状态 ==========

    fun setMockRunning(running: Boolean) {
        prefs.edit().putBoolean(KEY_IS_RUNNING, running).apply()
    }

    fun isMockRunning(): Boolean {
        return prefs.getBoolean(KEY_IS_RUNNING, false)
    }
}

// ========== JSON 扩展函数 ==========

fun LocationData.toJson(): String {
    return JSONObject().apply {
        put("latitude", latitude)
        put("longitude", longitude)
        put("altitude", altitude)
        put("accuracy", accuracy.toDouble())
        put("speed", speed.toDouble())
        put("bearing", bearing.toDouble())
        put("timestamp", timestamp)
        put("address", address)
        put("name", name)
    }.toString()
}

fun LocationData.Companion.fromJson(json: String): LocationData {
    val obj = JSONObject(json)
    return LocationData(
        latitude = obj.getDouble("latitude"),
        longitude = obj.getDouble("longitude"),
        altitude = obj.optDouble("altitude", 0.0),
        accuracy = obj.optDouble("accuracy", 10.0).toFloat(),
        speed = obj.optDouble("speed", 0.0).toFloat(),
        bearing = obj.optDouble("bearing", 0.0).toFloat(),
        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
        address = obj.optString("address", ""),
        name = obj.optString("name", "")
    )
}
