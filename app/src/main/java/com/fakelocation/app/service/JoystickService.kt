package com.fakelocation.app.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.fakelocation.app.R
import com.fakelocation.app.model.LocationData
import com.fakelocation.app.utils.LocationUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 悬浮摇杆服务 - 需要 SYSTEM_ALERT_WINDOW 权限
 */
class JoystickService : Service() {

    companion object {
        private const val TAG = "JoystickService"

        const val ACTION_START = "joystick_start"
        const val ACTION_STOP = "joystick_stop"

        @Volatile
        private var instance: JoystickService? = null

        fun isRunning(): Boolean = instance != null

        fun start(context: Context) {
            if (!canDrawOverlays(context)) {
                Log.w(TAG, "Cannot draw over other apps")
                return
            }
            val intent = Intent(context, JoystickService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, JoystickService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun canDrawOverlays(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }
    }

    private lateinit var windowManager: WindowManager
    private var joystickView: View? = null
    private var handleCircle: View? = null
    private var speedTextView: android.widget.TextView? = null

    private var maxRadius = 100f
    private var moveSpeed = 0f  // m/s
    private var bearing = 0f  // 度

    private var currentLat = 39.908722
    private var currentLng = 116.397497

    private var serviceScope: CoroutineScope? = null
    private var moveJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> createJoystick()
            ACTION_STOP -> {
                destroyJoystick()
                stopSelf()
            }
        }
        return START_STICKY
    }

    @SuppressLint("InflateParams")
    private fun createJoystick() {
        if (joystickView != null) return

        try {
            val notification = com.fakelocation.app.utils.NotificationHelper.buildNotification(
                this, "摇杆运行中", "拖动摇杆控制位置移动"
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(2001, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(2001, notification)
            }

            joystickView = LayoutInflater.from(this).inflate(R.layout.view_joystick, null)
            handleCircle = joystickView?.findViewById(R.id.handleCircle)
            speedTextView = joystickView?.findViewById(R.id.textSpeed)

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 100
                y = 200
            }

            windowManager.addView(joystickView, params)

            setupTouchListener(params)
            startLocationUpdateLoop()

        } catch (e: Exception) {
            Log.e(TAG, "Failed to create joystick", e)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchListener(params: WindowManager.LayoutParams) {
        var parentStartX = 0f
        var parentStartY = 0f

        handleCircle?.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    // 记录中心位置
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                }
                MotionEvent.ACTION_MOVE -> {
                    // 计算摇杆偏移（相对于父 View 中心）
                    val parentCenterX = (joystickView?.width ?: 200) / 2f
                    val parentCenterY = (joystickView?.height ?: 200) / 2f
                    val dx = event.rawX - (params.x + parentCenterX)
                    val dy = event.rawY - (params.y + parentCenterY)
                    val distance = sqrt(dx * dx + dy * dy)

                    if (distance > 10f) {
                        // 更新 handle 位置（使用 translationX/Y 相对父 View）
                        val ratio = maxRadius / distance
                        val tx = (dx * ratio).coerceIn(-maxRadius, maxRadius)
                        val ty = (dy * ratio).coerceIn(-maxRadius, maxRadius)
                        view.translationX = tx
                        view.translationY = ty

                        // 更新速度和方向
                        val normalizedX = dx / maxRadius.coerceAtLeast(1f)
                        val normalizedY = dy / maxRadius.coerceAtLeast(1f)
                        moveSpeed = (sqrt(normalizedX * normalizedX + normalizedY * normalizedY)).coerceIn(0f, 1f) * 30f
                        bearing = Math.toDegrees(atan2(-normalizedY.toDouble(), normalizedX.toDouble())).toFloat()
                        if (bearing < 0) bearing += 360f

                        speedTextView?.text = "%.1f m/s".format(moveSpeed)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    moveSpeed = 0f
                    bearing = 0f
                    view.translationX = 0f
                    view.translationY = 0f
                    speedTextView?.text = "0 m/s"
                }
            }
            true
        }

        // 外圈 - 拖动整个窗口
        joystickView?.findViewById<View>(R.id.mainCircle)?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    parentStartX = event.rawX
                    parentStartY = event.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - parentStartX
                    val dy = event.rawY - parentStartY
                    params.x += dx.toInt()
                    params.y += dy.toInt()
                    parentStartX = event.rawX
                    parentStartY = event.rawY
                    try {
                        windowManager.updateViewLayout(joystickView, params)
                    } catch (_: Exception) {}
                }
            }
            false
        }
    }

    private fun startLocationUpdateLoop() {
        moveJob?.cancel()
        moveJob = serviceScope?.launch {
            while (isActive) {
                if (moveSpeed > 0.1f) {
                    // 每 200ms 更新一次位置
                    val timeFactor = 0.2  // 200ms = 0.2秒
                    val latSpeed = moveSpeed / 111_000.0
                    val lngSpeed = moveSpeed / (111_000.0 * cos(Math.toRadians(currentLat)))
                    val bearingRad = Math.toRadians(bearing.toDouble())

                    currentLat += (latSpeed * sin(bearingRad) * timeFactor)
                    currentLng += (lngSpeed * cos(bearingRad) * timeFactor)
                }

                LocationUtils.setMockLocation(
                    this@JoystickService,
                    LocationData(
                        latitude = currentLat,
                        longitude = currentLng,
                        speed = moveSpeed,
                        bearing = bearing
                    ),
                    true
                )
                delay(200)
            }
        }
    }

    private fun destroyJoystick() {
        moveJob?.cancel()
        moveJob = null

        try {
            if (joystickView != null) {
                windowManager.removeView(joystickView)
                joystickView = null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove joystick", e)
        }

        LocationUtils.disableMockProvider(this)
    }

    override fun onDestroy() {
        destroyJoystick()
        serviceScope?.cancel()
        serviceScope = null
        instance = null
        super.onDestroy()
    }
}
