package com.fakelocation.app.ui

import android.os.Bundle
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.fakelocation.app.FakeLocationApp
import com.fakelocation.app.R
import com.fakelocation.app.databinding.ActivityRouteBinding
import com.fakelocation.app.model.LocationData
import com.fakelocation.app.model.RouteData
import com.fakelocation.app.model.RoutePoint
import com.fakelocation.app.service.MockLocationService
import com.fakelocation.app.utils.LocationUtils

/**
 * 路径模拟界面
 * 创建并播放移动路径
 */
class RouteActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRouteBinding
    private lateinit var prefs: com.fakelocation.app.utils.PreferenceManager

    private val waypoints = mutableListOf<RoutePoint>()
    private var isPlaying = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRouteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = FakeLocationApp.instance.preferenceManager

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        setupSpeedControl()
        setupClickListeners()
        updateUI()
    }

    private fun setupSpeedControl() {
        binding.seekSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                // 0-100 映射到 1-30 m/s
                val speed = 1f + progress * 0.29f
                binding.textSpeedValue.text = "%.1f m/s (%.0f km/h)".format(speed, speed * 3.6)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        binding.seekSpeed.progress = 30  // 默认约 10 m/s
    }

    private fun setupClickListeners() {
        // 添加当前位置作为途经点
        binding.btnAddCurrent.setOnClickListener {
            val realLocation = LocationUtils.getRealLocation(this)
            if (realLocation != null) {
                addWaypoint(realLocation)
            } else {
                Toast.makeText(this, "无法获取当前位置", Toast.LENGTH_SHORT).show()
            }
        }

        // 添加上次使用的位置
        binding.btnAddLast.setOnClickListener {
            val lastLocation = prefs.getLastLocation()
            if (lastLocation != null) {
                addWaypoint(lastLocation)
            } else {
                Toast.makeText(this, "没有历史位置", Toast.LENGTH_SHORT).show()
            }
        }

        // 清空路径
        binding.btnClearRoute.setOnClickListener {
            waypoints.clear()
            updateUI()
        }

        // 播放/停止
        binding.btnPlayRoute.setOnClickListener {
            if (isPlaying) {
                stopRoute()
            } else {
                playRoute()
            }
        }
    }

    private fun addWaypoint(location: LocationData) {
        val speed = 1f + binding.seekSpeed.progress * 0.29f
        waypoints.add(RoutePoint(location = location, speed = speed))
        updateUI()
        Toast.makeText(this, "已添加途经点 ${waypoints.size}", Toast.LENGTH_SHORT).show()
    }

    private fun playRoute() {
        if (waypoints.isEmpty()) {
            Toast.makeText(this, "请先添加至少一个途经点", Toast.LENGTH_SHORT).show()
            return
        }

        if (!LocationUtils.canMockLocation(this)) {
            Toast.makeText(this, "请先授予模拟位置权限", Toast.LENGTH_SHORT).show()
            LocationUtils.openMockLocationSettings(this)
            return
        }

        val loop = binding.switchLoop.isChecked
        val route = RouteData(name = "自定义路径", points = waypoints.toList(), loop = loop)

        // 先启动服务确保它在运行
        val firstLocation = route.points.first().location
        val settings = prefs.getSettings()
        if (!MockLocationService.isRunning()) {
            MockLocationService.start(this, firstLocation, settings.simulateNetworkLocation)
        }

        // 播放路径
        val service = MockLocationService::class.java
        // 通过 broadcast 或直接调用（需要服务实例）
        // 这里简化处理，直接在服务运行后通过反射调用 playRoute
        android.os.Handler(mainLooper).postDelayed({
            run {
                // 模拟路径播放 - 直接在服务中执行
                // 由于 playRoute 是公开方法，这里我们发送广播或者使用其他方式触发
                // 简化：直接创建一个一次性的 mock location 序列
                simulateRoutePlayback(route, settings.simulateNetworkLocation)
            }
        }, 1000)

        isPlaying = true
        updateUI()
        Toast.makeText(this, "开始路径模拟", Toast.LENGTH_SHORT).show()
    }

    private fun stopRoute() {
        isPlaying = false
        MockLocationService.stop(this)
        updateUI()
        Toast.makeText(this, "已停止", Toast.LENGTH_SHORT).show()
    }

    /**
     * 简化的路径播放实现
     */
    private fun simulateRoutePlayback(route: RouteData, simulateNetwork: Boolean) {
        val handler = android.os.Handler(mainLooper)
        var pointIndex = 0

        fun nextPoint() {
            if (!isPlaying) return
            if (pointIndex >= route.points.size) {
                if (route.loop) {
                    pointIndex = 0
                } else {
                    isPlaying = false
                    updateUI()
                    return
                }
            }

            val point = route.points[pointIndex]

            // 设置当前点位置
            val intent = android.content.Intent(this, MockLocationService::class.java).apply {
                action = MockLocationService.ACTION_UPDATE
                putExtra(MockLocationService.EXTRA_LATITUDE, point.location.latitude)
                putExtra(MockLocationService.EXTRA_LONGITUDE, point.location.longitude)
                putExtra(MockLocationService.EXTRA_SPEED, point.speed)
            }
            startService(intent)

            // 模拟移动到下一个点
            if (pointIndex < route.points.size - 1) {
                val nextPoint = route.points[pointIndex + 1]
                val distance = point.location.distanceTo(nextPoint.location)
                val speed = point.speed.coerceAtLeast(1f)
                val travelTime = (distance / speed * 1000).toLong().coerceAtMost(60_000L)

                // 分步移动
                val steps = (travelTime / 100).toInt().coerceIn(5, 200)
                var step = 0

                fun stepMove() {
                    if (!isPlaying) return
                    if (step >= steps) {
                        pointIndex++
                        handler.post { nextPoint() }
                        return
                    }

                    val ratio = step.toFloat() / steps
                    val lat = point.location.latitude + (nextPoint.location.latitude - point.location.latitude) * ratio
                    val lng = point.location.longitude + (nextPoint.location.longitude - point.location.longitude) * ratio

                    val moveIntent = android.content.Intent(this, MockLocationService::class.java).apply {
                        action = MockLocationService.ACTION_UPDATE
                        putExtra(MockLocationService.EXTRA_LATITUDE, lat)
                        putExtra(MockLocationService.EXTRA_LONGITUDE, lng)
                        putExtra(MockLocationService.EXTRA_BEARING,
                            point.location.bearingTo(nextPoint.location))
                    }
                    startService(moveIntent)

                    step++
                    handler.postDelayed({ stepMove() }, 100)
                }

                stepMove()
            } else {
                // 最后一个点，停留后循环或结束
                handler.postDelayed({
                    if (route.loop) {
                        pointIndex = 0
                        nextPoint()
                    } else {
                        isPlaying = false
                        updateUI()
                    }
                }, 2000)
            }
        }

        nextPoint()
    }

    private fun updateUI() {
        binding.textWaypointCount.text = "途经点: ${waypoints.size}"
        binding.btnPlayRoute.text = if (isPlaying) "停止模拟" else "开始模拟"
        binding.btnPlayRoute.isEnabled = waypoints.isNotEmpty() || isPlaying
        binding.btnClearRoute.isEnabled = waypoints.isNotEmpty() && !isPlaying

        // 显示路径信息
        if (waypoints.size >= 2) {
            val totalDist = waypoints.let { points ->
                var d = 0f
                for (i in 0 until points.size - 1) {
                    d += points[i].location.distanceTo(points[i + 1].location)
                }
                d
            }
            binding.textRouteInfo.text = "总距离: %.2f km".format(totalDist / 1000)
        } else {
            binding.textRouteInfo.text = ""
        }
    }
}
