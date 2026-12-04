package com.fakelocation.app

import android.app.Application
import android.util.Log
import com.fakelocation.app.utils.PreferenceManager

/**
 * 应用主类 - 初始化全局配置
 */
class FakeLocationApp : Application() {

    lateinit var preferenceManager: PreferenceManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        try {
            preferenceManager = PreferenceManager(this)
        } catch (e: Exception) {
            Log.e("FakeLocationApp", "Failed to init PreferenceManager", e)
            // 用空壳初始化，防止 MainActivity 崩溃
            preferenceManager = PreferenceManager(this)
        }
    }

    companion object {
        lateinit var instance: FakeLocationApp
            private set
    }
}
