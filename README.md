# 虚拟定位 (FakeLocation)

一款免 Root 的 Android 虚拟定位工具，类似于 [XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation)，但基于 Android 原生 Mock Location API 实现，**无需 Root 权限**。

## ⚠️ 免责声明

本项目仅供学习研究和开发测试使用。**请勿用于任何违法用途**，包括但不限于伪造考勤打卡、欺骗地理位置服务等。使用者需自行承担所有法律责任。

---

## ✨ 功能特性

- **🗺️ 地图选点** - 在 Google Maps 上点选任意位置
- **🎯 精准定位** - 支持直接输入经纬度坐标
- **🕹️ 悬浮摇杆** - 在任意界面上控制位置移动（类似 XposedFakeLocation 的 Joystick）
- **🛤️ 路径模拟** - 规划并自动播放移动路径
- **📚 历史记录** - 保存常去位置，一键切换
- **🌐 双 Provider** - 同时模拟 GPS 和 Network 定位
- **🔄 平滑移动** - 路径间自动插值，模拟真实轨迹

## 🔧 技术原理

### 为什么免 Root？

XposedFakeLocation 需要 Xposed/LSPosed 框架（需要 Root），因为它使用 **Hook 技术** 拦截系统的定位 API。

本项目使用 **Android 原生 Mock Location API**：

```
LocationManager.setTestProviderLocation(provider, location)
```

这是 Android 系统为开发者测试设计的官方接口。只要用户在**开发者选项**中授权本应用为"模拟位置信息应用"，即可向系统注入虚假位置，**无需 Root**。

### 工作流程

```
用户授权模拟位置权限
        ↓
LocationUtils.enableMockProvider()
        ↓ 创建/启用 GPS_PROVIDER 和 NETWORK_PROVIDER
MockLocationService (前台服务)
        ↓ 每 200ms 调用一次
LocationUtils.setMockLocation()
        ↓
LocationManager.setTestProviderLocation()
        ↓
系统返回虚假位置给所有 App
```

## 📱 使用步骤

### 1. 编译安装

```bash
# 克隆项目
git clone https://github.com/yourusername/FakeLocation.git
cd FakeLocation

# 使用 Android Studio 打开，连接设备后点击运行
# 或命令行编译
./gradlew assembleDebug
```

### 2. 配置开发者选项

1. 打开手机 **设置 → 关于手机**
2. 连续点击 **版本号** 7次，开启开发者模式
3. 返回设置，进入 **开发者选项**
4. 找到 **模拟位置信息应用**（或"选择模拟位置信息应用"）
5. 选择本应用（FakeLocation）

### 3. 可选配置

- **悬浮窗权限**（Android 6.0+）：系统设置 → 应用 → 权限 → 悬浮窗
- **通知权限**（Android 13+）：允许通知以显示服务状态

### 4. 使用

1. 打开 App，点击 **地图选点** 或直接输入坐标
2. 选择目标位置后确认
3. 返回主界面点击 **开始模拟**
4. 打开钉钉打卡，此时会显示虚拟位置

## 🛡️ 钉钉检测机制与应对

钉钉等 App 会检测虚拟定位，常见手段包括：

| 检测方式 | 原理 | 本项目应对 |
|---------|------|-----------|
| Mock Location 检测 | 检查 Settings.Secure.ALLOW_MOCK_LOCATION | 使用 setTestProviderLocation 注入，不走标准 Mock Location 标记 |
| 多 Provider 检测 | 同时查询 GPS/WiFi/基站定位 | 同时模拟 GPS_PROVIDER 和 NETWORK_PROVIDER |
| 精度/速度异常检测 | 检查精度突变、速度超物理极限 | 支持设置合理精度和速度 |
| 时间戳一致性 | 检查 GPS 时间和系统时间是否同步 | 注入实时时间戳 |

> **注意**：钉钉的检测会持续更新，无法保证永久有效。建议合理使用，避免频繁切换位置。

## 📦 项目结构

```
FakeLocation/
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── java/com/fakelocation/app/
│   │   ├── FakeLocationApp.kt          # Application 类
│   │   ├── model/
│   │   │   └── Models.kt               # 数据模型
│   │   ├── service/
│   │   │   ├── MockLocationService.kt  # 核心定位服务
│   │   │   └── JoystickService.kt      # 悬浮摇杆服务
│   │   ├── utils/
│   │   │   ├── LocationUtils.kt        # 位置 API 封装
│   │   │   ├── PreferenceManager.kt    # 持久化存储
│   │   │   └── NotificationHelper.kt   # 通知工具
│   │   └── ui/
│   │       ├── MainActivity.kt          # 主界面
│   │       ├── MapSelectActivity.kt     # 地图选点
│   │       ├── HistoryActivity.kt       # 历史记录
│   │       └── RouteActivity.kt         # 路径规划
│   └── res/                             # 布局、资源文件
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

## 🔨 构建配置

### Google Maps API Key

需要在 [Google Cloud Console](https://console.cloud.google.com/) 申请 API Key，然后修改：

```xml
<!-- AndroidManifest.xml -->
<meta-data
    android:name="com.google.android.geo.API_KEY"
    android:value="YOUR_GOOGLE_MAPS_API_KEY" />
```

### 最低系统要求

- Android 7.0 (API 24) 及以上
- 需要支持 Google Play Services

## 🔍 与 XposedFakeLocation 对比

| 特性 | XposedFakeLocation | 本项目 |
|-----|-------------------|-------|
| 需要 Root | ✅ 是 | ❌ 否 |
| 需要 Xposed | ✅ 是 | ❌ 否 |
| 实现原理 | Hook 系统 API | Mock Location API |
| 地图选点 | ✅ | ✅ |
| 悬浮摇杆 | ✅ | ✅ |
| 路径回放 | ✅ | ✅ |
| 抗检测能力 | 强（直接 Hook） | 中（系统级注入） |
| 安装难度 | 高（需刷 Xposed） | 低（普通安装） |
| 兼容性 | 受 Xposed 版本限制 | Android 7.0+ 通用 |

## 📝 License

本项目仅供学习交流使用。

## 🤝 致谢

- [影梭 (GoGoGo)](https://github.com/zcshou/gogogo) - 优秀的免 Root 虚拟定位参考项目
- [XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) - 功能丰富的 Xposed 定位模块
- [FakeTraveler](https://github.com/mcastillof/FakeTraveler) - 早期开源 Mock Location 项目
