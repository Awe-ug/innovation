package com.fakelocation.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fakelocation.app.FakeLocationApp
import com.fakelocation.app.R
import com.fakelocation.app.databinding.ActivityHistoryBinding
import com.fakelocation.app.model.LocationData
import com.fakelocation.app.service.MockLocationService

/**
 * 历史记录界面
 * 显示和管理使用过的位置
 */
class HistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistoryBinding
    private lateinit var prefs: com.fakelocation.app.utils.PreferenceManager
    private lateinit var adapter: HistoryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = FakeLocationApp.instance.preferenceManager

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        setupRecyclerView()
        loadHistory()

        binding.btnClear.setOnClickListener {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("清空历史")
                .setMessage("确定要清空所有历史记录吗？")
                .setPositiveButton("清空") { _, _ ->
                    prefs.clearHistory()
                    loadHistory()
                    Toast.makeText(this, "已清空", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("取消", null)
                .show()
        }
    }

    private fun setupRecyclerView() {
        adapter = HistoryAdapter { location ->
            // 点击历史记录项，开始模拟
            val settings = prefs.getSettings()
            MockLocationService.start(
                this,
                location.copy(accuracy = settings.defaultAccuracy),
                settings.simulateNetworkLocation
            )
            Toast.makeText(this, "开始模拟: ${location.address}", Toast.LENGTH_SHORT).show()
            finish()
        }

        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
    }

    private fun loadHistory() {
        val history = prefs.getHistory()
        adapter.submitList(history)
        binding.emptyView.visibility = if (history.isEmpty()) View.VISIBLE else View.GONE
        binding.recyclerView.visibility = if (history.isEmpty()) View.GONE else View.VISIBLE
    }

    override fun onResume() {
        super.onResume()
        loadHistory()
    }
}

/**
 * 历史记录适配器
 */
class HistoryAdapter(
    private val onClick: (LocationData) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

    private var items: List<LocationData> = emptyList()

    fun submitList(newItems: List<LocationData>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount() = items.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        fun bind(location: LocationData) {
            val binding = com.fakelocation.app.databinding.ItemHistoryBinding.bind(itemView)
            binding.textName.text = location.name.ifEmpty { "位置 ${position + 1}" }
            binding.textCoords.text = "${location.latitude.formatCoord()}, ${location.longitude.formatCoord()}"
            binding.textAddress.text = location.address.ifEmpty { "${location.latitude.formatCoord()}, ${location.longitude.formatCoord()}" }

            itemView.setOnClickListener { onClick(location) }
        }
    }
}

private fun Double.formatCoord(): String = "%.6f".format(this)
