package com.fakelocation.app.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.fakelocation.app.FakeLocationApp
import com.fakelocation.app.R
import com.fakelocation.app.databinding.ActivityMapSelectBinding
import com.fakelocation.app.model.LocationData
import com.fakelocation.app.service.MockLocationService
import com.fakelocation.app.utils.LocationUtils
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.LatLng

/**
 * 地图选点界面 - 使用 MapView
 */
class MapSelectActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var binding: ActivityMapSelectBinding
    private lateinit var prefs: com.fakelocation.app.utils.PreferenceManager

    private var googleMap: GoogleMap? = null
    private var selectedLatLng: LatLng? = null

    // 默认中心（北京天安门）
    private val defaultCenter = LatLng(39.908722, 116.397497)
    private val defaultZoom = 15f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMapSelectBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = FakeLocationApp.instance.preferenceManager

        // 初始化 MapView
        binding.mapView.onCreate(savedInstanceState)
        binding.mapView.getMapAsync(this)

        setupClickListeners()
    }

    private fun setupClickListeners() {
        binding.btnBack.setOnClickListener { finish() }
        binding.fabMyLocation.setOnClickListener { moveToMyLocation() }
        binding.btnConfirm.setOnClickListener { confirmLocation() }
        binding.btnSearch.setOnClickListener { performSearch() }
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        setupMap()
    }

    private fun setupMap() {
        val map = googleMap ?: return

        map.uiSettings.apply {
            isZoomControlsEnabled = true
            isMyLocationButtonEnabled = false
            isCompassEnabled = true
        }

        try { map.isMyLocationEnabled = true } catch (_: Exception) {}

        val lastLocation = prefs.getLastLocation()
        val target = if (lastLocation != null) {
            LatLng(lastLocation.latitude, lastLocation.longitude)
        } else {
            defaultCenter
        }

        selectedLatLng = target
        moveCameraTo(target, defaultZoom)

        map.setOnMapClickListener { latLng ->
            selectedLatLng = latLng
            updateConfirmPanel(latLng)
        }

        map.setOnMapLongClickListener { latLng ->
            selectedLatLng = latLng
            updateConfirmPanel(latLng)
            Toast.makeText(this, "已选择位置", Toast.LENGTH_SHORT).show()
        }

        selectedLatLng?.let { updateConfirmPanel(it) }
    }

    private fun moveCameraTo(target: LatLng, zoom: Float) {
        googleMap?.animateCamera(
            CameraUpdateFactory.newLatLngZoom(target, zoom),
            500, null
        )
    }

    private fun moveToMyLocation() {
        val realLocation = LocationUtils.getRealLocation(this)
        if (realLocation != null) {
            val latLng = LatLng(realLocation.latitude, realLocation.longitude)
            selectedLatLng = latLng
            moveCameraTo(latLng, defaultZoom)
            updateConfirmPanel(latLng)
        } else {
            Toast.makeText(this, "无法获取当前位置", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateConfirmPanel(latLng: LatLng) {
        binding.textCoords.text = "${latLng.latitude.formatCoord()}, ${latLng.longitude.formatCoord()}"
    }

    private fun performSearch() {
        val query = binding.editSearch.text.toString().trim()
        if (query.isEmpty()) {
            Toast.makeText(this, "请输入搜索内容", Toast.LENGTH_SHORT).show()
            return
        }

        val hotSpots = mapOf(
            "北京" to LatLng(39.908722, 116.397497),
            "上海" to LatLng(31.230416, 121.473701),
            "广州" to LatLng(23.129163, 113.264435),
            "深圳" to LatLng(22.543099, 114.057865),
            "杭州" to LatLng(30.274085, 120.15507),
            "成都" to LatLng(30.572815, 104.066801),
            "南京" to LatLng(32.060255, 118.796877),
            "武汉" to LatLng(30.592849, 114.305539),
            "西安" to LatLng(34.341568, 108.939898),
            "重庆" to LatLng(29.563009, 106.551556),
            "天津" to LatLng(39.084158, 117.200983),
            "苏州" to LatLng(31.298979, 120.585291),
            "香港" to LatLng(22.319304, 114.169361),
            "澳门" to LatLng(22.198745, 113.543872),
            "台北" to LatLng(25.033, 121.5654),
            "东京" to LatLng(35.6762, 139.6503),
            "首尔" to LatLng(37.5665, 126.978),
            "纽约" to LatLng(40.7128, -74.006),
            "伦敦" to LatLng(51.5074, -0.1278),
            "巴黎" to LatLng(48.8566, 2.3522)
        )

        val matched = hotSpots.entries.firstOrNull { (key, _) ->
            query.contains(key) || key.contains(query)
        }

        if (matched != null) {
            selectedLatLng = matched.value
            moveCameraTo(matched.value, 13f)
            updateConfirmPanel(matched.value)
            Toast.makeText(this, "已定位到: ${matched.key}", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "未找到匹配地点，请在地图上点击选择", Toast.LENGTH_LONG).show()
        }
    }

    private fun confirmLocation() {
        val latLng = selectedLatLng ?: run {
            Toast.makeText(this, "请先在地图上选择位置", Toast.LENGTH_SHORT).show()
            return
        }

        if (!LocationUtils.canMockLocation(this)) {
            Toast.makeText(this, "请先授予模拟位置权限", Toast.LENGTH_SHORT).show()
            LocationUtils.openMockLocationSettings(this)
            return
        }

        val location = LocationData(
            latitude = latLng.latitude,
            longitude = latLng.longitude,
            name = "地图选点",
            address = "${latLng.latitude.formatCoord()}, ${latLng.longitude.formatCoord()}"
        )

        prefs.addToHistory(location)

        if (MockLocationService.isRunning()) {
            val intent = android.content.Intent(this, MockLocationService::class.java).apply {
                action = MockLocationService.ACTION_UPDATE
                putExtra(MockLocationService.EXTRA_LATITUDE, location.latitude)
                putExtra(MockLocationService.EXTRA_LONGITUDE, location.longitude)
            }
            startService(intent)
            Toast.makeText(this, "位置已更新", Toast.LENGTH_SHORT).show()
        } else {
            val settings = prefs.getSettings()
            MockLocationService.start(
                this,
                location.copy(accuracy = settings.defaultAccuracy),
                settings.simulateNetworkLocation
            )
            Toast.makeText(this, "开始模拟位置", Toast.LENGTH_SHORT).show()
        }

        finish()
    }

    private fun Double.formatCoord(): String = "%.6f".format(this)

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        binding.mapView.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        binding.mapView.onLowMemory()
    }
}
