# 天气预报 App

一个基于 Android 的天气预报应用，支持**城市搜索**和 **GPS 自动定位**，展示实时天气、今日详情、空气质量（AQI）和未来 6 天预报。全部数据来自**免费公开接口，无需 API Key**。

## 功能特性

- **城市搜索**：手动输入城市名称查询天气（支持中英文城市名）
- **自动定位**：首次启动通过 GPS / 网络定位获取当前城市并自动加载天气，含多层降级策略
- **实时天气**：当前温度、天气描述、体感温度
- **今日详情**：日期、温度范围、风力风向、湿度、气压、能见度
- **空气质量**：按中国 AQI 标准（HJ 633-2012）基于 PM2.5 计算，展示 AQI 等级、PM2.5 / PM10
- **未来 6 天预报**：横向滚动列表，配 Emoji 天气图标

## 数据来源（均免费，无需 API Key）

| 数据 | 接口 |
| ---- | ---- |
| 天气数据 | [wttr.in](https://wttr.in) |
| 空气质量 | [Open-Meteo Air Quality API](https://open-meteo.com) |
| 逆地理编码 | 系统 Geocoder（国内 ROM 走百度服务）+ [Nominatim](https://nominatim.openstreetmap.org) |
| IP 定位降级 | [ip-api.com](http://ip-api.com) + 太平洋 pconline |

## 核心技术点

本项目为课程实训项目，重点演示以下 Android 开发技术：

1. **异步任务 / 多线程**：网络请求在子线程（`new Thread()`）执行，不阻塞 UI 主线程
2. **Handler 消息传递**：子线程完成网络请求与 JSON 解析后，通过 `Handler.sendMessage()` 回主线程更新 UI，严格遵循「子线程不直接操作控件」原则
3. **JSON 解析**：解析 wttr.in（`current_condition` / `weather` / `nearest_area`）和 Open-Meteo AQI 数据结构
4. **GPS 定位 + 逆地理编码**：三级降级策略（GPS 定位 → IP 定位 → 默认城市），双通道逆地理编码保证国内环境可用
5. **RecyclerView**：横向滚动列表 + 自定义 Adapter 展示 6 天预报
6. **运行时权限**：定位权限的动态申请与拒绝降级处理

## 技术栈 / 环境

| 项目 | 版本 |
| ---- | ---- |
| 语言 | Java |
| minSdk / targetSdk / compileSdk | 24 / 34 / 34 |
| Android Gradle Plugin | 8.2.0 |
| Gradle | 8.4 |
| 依赖 | appcompat 1.6.1、recyclerview 1.3.2、constraintlayout 2.1.4、material 1.10.0 |

> `settings.gradle` 中已配置阿里云 Maven 镜像，国内构建下载依赖更快。

## 目录结构

```
.
├── app/
│   ├── src/main/
│   │   ├── java/com/weather/app/
│   │   │   ├── MainActivity.java      # 主界面：定位、搜索、网络请求、JSON 解析
│   │   │   ├── WeatherData.java       # 天气数据模型类
│   │   │   └── ForecastAdapter.java   # 6 天预报列表适配器（含 Emoji 图标映射）
│   │   ├── res/
│   │   │   ├── layout/                # 布局文件
│   │   │   ├── drawable/              # 卡片 / 搜索栏 / 列表项背景
│   │   │   └── values/                # 颜色、字符串、主题
│   │   └── AndroidManifest.xml
│   └── build.gradle                   # app 模块构建配置
├── build.gradle                       # 顶层构建配置
├── settings.gradle                    # 仓库与模块配置
├── gradle.properties
└── gradle/wrapper/                    # Gradle Wrapper 配置
```

## 运行方法

1. 用 **Android Studio** 打开项目根目录（`build.gradle` 所在层级）
2. 等待 Gradle 同步完成
3. 连接真机或启动模拟器，点击 Run ▶
4. 首次启动会请求定位权限：
   - 允许 → 自动定位当前城市并加载天气
   - 拒绝 → 降级为 IP 定位，再失败则使用默认城市

> 真机测试建议：手动输入城市名查询（如「北京」「上海」「南昌」），定位功能在模拟器中通常走 IP 降级通道。

## 说明

- 本项目的天气、空气质量、定位数据均依赖上述公开免费接口，网络不可用时可能加载失败，属正常现象。
- 编译产物（`build/`、`.gradle/`、`local.properties`、`.idea/` 等）已通过 `.gitignore` 忽略，不参与版本管理。
