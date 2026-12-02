package com.fakelocation.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.fakelocation.app.FakeLocationApp
import com.fakelocation.app.R
import com.fakelocation.app.databinding.ActivityMainBinding
import com.fakelocation.app.model.LocationData
import com.fakelocation.app.service.MockLocationService
import com.fakelocation.app.utils.LocationUtils
import com.fakelocation.app.utils.PreferenceManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * 主界面 Activity
 * 显示当前状态、权限检查、各种功能入口
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: PreferenceManager

    companion object {
        private const val REQUEST_LOCATION_PERMISSIONS = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = FakeLocationApp.instance.preferenceManager

        setupToolbar()
        checkPermissions()
        setupClickListeners()
        updateUI()
    }

    override fun onResume() {
        super.onResume()
        checkMockPermission()
        updateUI()
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbar)
    }

    /**
     * 检查所有必要的权限
     */
    private fun checkPermissions() {
        val neededPermissions = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            neededPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            neededPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (neededPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                neededPermissions.toTypedArray(),
                REQUEST_LOCATION_PERMISSIONS
            )
        }
    }

    /**
     * 检查模拟位置权限
     */
    private fun checkMockPermission() {
        val hasPermission = LocationUtils.canMockLocation(this)
        binding.permissionCard.visibility = if (hasPermission) android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun setupClickListeners() {
        // 打开权限设置
        binding.btnOpenSettings.setOnClickListener {
            LocationUtils.openMockLocationSettings(this)
        }

        // 切换模拟状态
        binding.btnToggleMock.setOnClickListener {
            toggleMockLocation()
        }

        // 地图选点
        binding.cardMapSelect.setOnClickListener {
            startActivity(android.content.Intent(this, MapSelectActivity::class.java))
        }

        // 输入坐标
        binding.cardCoords.setOnClickListener {
            showCoordsInputDialog()
        }

        // 历史记录
        binding.cardHistory.setOnClickListener {
            startActivity(android.content.Intent(this, HistoryActivity::class.java))
        }

        // 路径模拟
        binding.cardRoute.setOnClickListener {
            startActivity(android.content.Intent(this, RouteActivity::class.java))
        }
    }

    /**
     * 切换模拟位置状态
     */
    private fun toggleMockLocation() {
        if (MockLocationService.isRunning()) {
            // 停止模拟
            MockLocationService.stop(this)
            Toast.makeText(this, "已停止模拟位置", Toast.LENGTH_SHORT).show()
        } else {
            // 开始模拟（使用上次的位置）
            if (!LocationUtils.canMockLocation(this)) {
                Toast.makeText(this, "请先授予模拟位置权限", Toast.LENGTH_SHORT).show()
                LocationUtils.openMockLocationSettings(this)
                return
            }

            val lastLocation = prefs.getLastLocation()
            if (lastLocation != null) {
                startMockWithLocation(lastLocation)
            } else {
                Toast.makeText(this, "请先选择一个位置", Toast.LENGTH_SHORT).show()
                startActivity(android.content.Intent(this, MapSelectActivity::class.java))
            }
        }
        updateUI()
    }

    /**
     * 使用指定位置开始模拟
     */
    private fun startMockWithLocation(location: LocationData) {
        val settings = prefs.getSettings()
        MockLocationService.start(
            this,
            location.copy(
                accuracy = settings.defaultAccuracy,
                speed = location.speed.ifZero(settings.defaultSpeed)
            ),
            settings.simulateNetworkLocation
        )
        prefs.addToHistory(location)
        Toast.makeText(this, "开始模拟: ${location.latitude}, ${location.longitude}", Toast.LENGTH_SHORT).show()
        updateUI()
    }

    /**
     * 显示坐标输入对话框
     */
    private fun showCoordsInputDialog() {
        val input = android.widget.EditText(this).apply {
            hint = getString(R.string.hint_coord_input)
            inputType = android.text.InputType.TYPE_CLASS_TEXT
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("输入坐标")
            .setView(input)
            .setPositiveButton("确定") { _, _ ->
                val text = input.text.toString().trim()
                try {
                    val parts = text.split("[,，\\s]+".toRegex())
                    if (parts.size >= 2) {
                        val lat = parts[0].toDouble()
                        val lng = parts[1].toDouble()
                        if (lat in -90.0..90.0 && lng in -180.0..180.0) {
                            val location = LocationData(
                                latitude = lat,
                                longitude = lng,
                                name = "手动输入",
                                address = "${lat.formatCoord()}, ${lng.formatCoord()}"
                            )
                            startMockWithLocation(location)
                        } else {
                            Toast.makeText(this, "坐标超出有效范围", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(this, "请输入有效的坐标格式", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "解析坐标失败", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /**
     * 更新 UI 状态
     */
    private fun updateUI() {
        val isRunning = MockLocationService.isRunning()
        binding.btnToggleMock.text = if (isRunning) getString(R.string.stop_mock) else getString(R.string.start_mock)
        binding.btnToggleMock.backgroundTintList = ContextCompat.getColorStateList(
            this,
            if (isRunning) R.color.colorError else R.color.colorSuccess
        )

        val lastLocation = prefs.getLastLocation()
        if (lastLocation != null) {
            binding.coordsText.text = "${lastLocation.latitude.formatCoord()}, ${lastLocation.longitude.formatCoord()}"
            binding.addressText.text = lastLocation.address.ifEmpty { lastLocation.name }
        } else {
            binding.coordsText.text = "--, --"
            binding.addressText.text = ""
        }

        binding.statusText.text = if (isRunning) getString(R.string.service_running) else getString(R.string.service_stopped)
        binding.statusText.setTextColor(
            ContextCompat.getColor(
                this,
                if (isRunning) R.color.colorSuccess else R.color.colorTextSecondary
            )
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCATION_PERMISSIONS) {
            val granted = grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (!granted) {
                Toast.makeText(this, "部分权限未获取，某些功能可能受限", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun Float.ifZero(default: Float): Float = if (this == 0f) default else this
    private fun Double.formatCoord(): String = "%.6f".format(this)
}
