package com.fakelocation.app

import android.app.Application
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
        preferenceManager = PreferenceManager(this)
    }

    companion object {
        lateinit var instance: FakeLocationApp
            private set
    }
}
