package com.weather.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * =====================================================
 * 天气预报 APP — 主界面 Activity
 * =====================================================
 *
 * 【实验核心技术点实现】
 *
 * 1. 异步任务/多线程：
 *    网络请求在子线程（new Thread()）中执行，不在 UI 主线程阻塞。
 *
 * 2. Handler 消息传递：
 *    子线程完成网络请求和JSON解析后，通过 Handler.sendMessage()
 *    将结果发送回主线程，由 Handler.handleMessage() 切换回主线程更新UI。
 *    严格遵循"子线程不直接操作UI控件"的原则。
 *
 * 3. JSON 数据解析：
 *    完整解析 wttr.in 接口返回的 JSON 数据（current_condition、
 *    weather、nearest_area），以及 Open-Meteo 空气质量接口返回的
 *    AQI 数据（european_aqi、PM2.5、PM10）。
 *
 * 4. 城市输入查询 + GPS自动定位：
 *    支持手动输入城市名称查询；首次启动自动通过GPS/网络定位获取
 *    当前城市，并通过逆地理编码（Nominatim API）解析城市名称后
 *    自动加载天气。多层降级策略确保在各种环境下都能工作。
 *
 * 5. 布局分层：
 *    顶部实时天气区 → 当日详情区 → 横向滚动6天预报列表
 *
 * 【数据来源】
 * - 天气数据：wttr.in（免费，无需 API Key）
 * - 空气质量：Open-Meteo Air Quality API（免费，无需 API Key）
 * - 逆地理编码：Nominatim（OpenStreetMap，免费，无需 API Key）
 * - IP定位降级：wttr.in 自动IP定位
 */
public class MainActivity extends AppCompatActivity {

    // ==================== 常量定义 ====================

    /** Handler 消息类型：天气数据加载成功 */
    private static final int MSG_DATA_LOADED = 1;
    /** Handler 消息类型：网络请求或解析出错 */
    private static final int MSG_ERROR = 2;

    /** 运行时权限请求码：定位权限 */
    private static final int REQUEST_LOCATION_PERMISSION = 100;

    /** 默认城市（定位失败时使用） */
    private static final String DEFAULT_CITY = "南昌";

    // ==================== UI 控件引用 ====================

    // 搜索栏
    private EditText etCity;
    private Button btnSearch;

    // 实时天气区
    private TextView tvCityName;
    private TextView tvCurrentTemp;
    private TextView tvWeatherDesc;
    private TextView tvFeelsLike;
    private ProgressBar progressBar;

    // 今日详情区
    private TextView tvDate;
    private TextView tvTempRange;
    private TextView tvWind;
    private TextView tvHumidity;
    private TextView tvPressure;
    private TextView tvVisibility;
    private TextView tvAqiLevel;
    private TextView tvAqiDetail;

    // 6天预报列表
    private RecyclerView rvForecast;
    private ForecastAdapter forecastAdapter;
    private final List<WeatherData.DailyForecast> forecastList = new ArrayList<>();

    // ==================== 定位相关 ====================
    /** 系统定位服务 */
    private LocationManager locationManager;
    /** 是否正在执行定位流程（防止重复触发） */
    private boolean isLocating = false;

    // ==================== Handler：子线程 → 主线程 消息桥梁 ====================

    /**
     * 【核心技术点 - Handler】
     *
     * Handler 绑定到主线程的 Looper，负责接收子线程发送的 Message，
     * 并在主线程执行 handleMessage() 中的 UI 更新操作。
     *
     * 工作流程：
     * 子线程 → handler.obtainMessage(WHAT, obj) → handler.sendMessage(msg)
     *        → Handler.handleMessage() 在主线程执行 → 更新 UI
     */
    private final Handler handler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(@NonNull Message msg) {
            switch (msg.what) {
                case MSG_DATA_LOADED:
                    // 子线程已完成数据解析，切换到主线程更新界面
                    WeatherData data = (WeatherData) msg.obj;
                    updateUI(data);
                    break;

                case MSG_ERROR:
                    // 子线程报告错误，主线程弹 Toast 提示
                    String errorMsg = (String) msg.obj;
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, errorMsg, Toast.LENGTH_LONG).show();
                    break;
            }
        }
    };

    // ==================== Activity 生命周期 ====================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();                     // 初始化控件引用
        setupRecyclerView();             // 配置横向预报列表
        setupListeners();                // 设置事件监听

        // ★ 启动定位流程：GPS定位 → 逆地理编码 → 自动加载当前城市天气
        requestLocationAndFetch();
    }

    // ==================== 界面初始化 ====================

    /**
     * 获取布局文件中所有控件的引用
     */
    private void initViews() {
        // 搜索栏
        etCity = findViewById(R.id.et_city);
        btnSearch = findViewById(R.id.btn_search);

        // 实时天气区
        tvCityName = findViewById(R.id.tv_city_name);
        tvCurrentTemp = findViewById(R.id.tv_current_temp);
        tvWeatherDesc = findViewById(R.id.tv_weather_desc);
        tvFeelsLike = findViewById(R.id.tv_feels_like);
        progressBar = findViewById(R.id.progress_bar);

        // 今日详情区
        tvDate = findViewById(R.id.tv_date);
        tvTempRange = findViewById(R.id.tv_temp_range);
        tvWind = findViewById(R.id.tv_wind);
        tvHumidity = findViewById(R.id.tv_humidity);
        tvPressure = findViewById(R.id.tv_pressure);
        tvVisibility = findViewById(R.id.tv_visibility);
        tvAqiLevel = findViewById(R.id.tv_aqi_level);
        tvAqiDetail = findViewById(R.id.tv_aqi_detail);

        // 预报列表
        rvForecast = findViewById(R.id.rv_forecast);
    }

    /**
     * 配置横向 RecyclerView（用于未来6天预报）
     */
    private void setupRecyclerView() {
        forecastAdapter = new ForecastAdapter(forecastList);
        LinearLayoutManager layoutManager = new LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,     // 横向滚动
                false
        );
        rvForecast.setLayoutManager(layoutManager);
        rvForecast.setAdapter(forecastAdapter);
    }

    /**
     * 设置搜索按钮和键盘搜索事件的监听器
     */
    private void setupListeners() {
        // 搜索按钮点击
        btnSearch.setOnClickListener(v -> {
            String city = etCity.getText().toString().trim();
            if (!city.isEmpty()) {
                fetchWeather(city);
            } else {
                Toast.makeText(this, "请输入城市名称", Toast.LENGTH_SHORT).show();
            }
        });

        // 键盘搜索键（回车）
        etCity.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String city = etCity.getText().toString().trim();
                if (!city.isEmpty()) {
                    fetchWeather(city);
                }
                return true;
            }
            return false;
        });
    }

    // ==================== 定位流程（GPS → 逆地理编码 → 天气查询） ====================

    /**
     * 启动定位流程
     *
     * 流程：
     *   Step 1: 检查定位权限是否已授权
     *   Step 2a: 已授权 → 通过 GPS/网络获取设备经纬度
     *   Step 2b: 未授权 → 向用户请求定位权限
     *   Step 3: 获取经纬度后，通过 Nominatim API 逆地理编码得到城市名
     *   Step 4: 用城市名查询天气
     *
     * 降级策略（三层保障）：
     *   Layer 1: GPS/网络定位 + Nominatim 逆地理编码（最准确）
     *   Layer 2: wttr.in IP 定位（无需GPS，基于IP估算）
     *   Layer 3: 硬编码默认城市"南昌"（最终降级）
     */
    private void requestLocationAndFetch() {
        if (isLocating) return;  // 防止重复触发
        isLocating = true;

        // Step 1: 检查权限
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            // 权限已授权 → 直接定位
            locateAndFetchWeather();
        } else {
            // 未授权 → 向用户请求权限
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    REQUEST_LOCATION_PERMISSION);
        }
    }

    /**
     * 处理定位权限请求结果（系统回调）
     */
    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_LOCATION_PERMISSION) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // 用户同意 → 开始定位
                locateAndFetchWeather();
            } else {
                // 用户拒绝 → 使用 IP 定位降级
                Toast.makeText(this, "定位权限被拒绝，将通过网络IP估算位置",
                        Toast.LENGTH_SHORT).show();
                ipGeoFallback();
            }
        }
    }

    /**
     * Step 2: 通过 GPS / 网络获取设备经纬度
     *
     * 策略（快速失败，不等待GPS冷启动）：
     *   1. 优先读取 Android 系统缓存的最近一次定位记录
     *   2. 缓存有效（2小时内）→ 走 Nominatim 逆地理编码
     *   3. 无缓存或过期 → 直接降级到 IP 定位（秒级响应）
     *
     * 说明：Android 底层自动融合 GPS + 北斗 + GLONASS + Galileo，
     * 开发者无需也无法手动选择卫星系统。设备芯片会自动选用可用星座。
     * 模拟器因无真实定位硬件，缓存通常为空，会直接走 IP 降级通道。
     */
    private void locateAndFetchWeather() {
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        if (locationManager == null) {
            ipGeoFallback();
            return;
        }

        Location bestLocation = null;

        try {
            // 读取系统缓存的最近定位（GPS/网络/北斗等所有来源）
            Location gpsLoc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            Location networkLoc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);

            // 取最新的那条
            if (gpsLoc != null && (networkLoc == null || gpsLoc.getTime() > networkLoc.getTime())) {
                bestLocation = gpsLoc;
            } else if (networkLoc != null) {
                bestLocation = networkLoc;
            }
        } catch (SecurityException e) {
            ipGeoFallback();
            return;
        }

        // 缓存有效判定：2 小时内（GPS 冷启动首次定位需 30s~2min，
        // 但缓存位置由其他 App（如地图、外卖）触发更新，通常很新鲜）
        if (bestLocation != null
                && (System.currentTimeMillis() - bestLocation.getTime()) < 7200_000) {
            reverseGeocodeThenFetch(bestLocation);
        } else {
            // 无有效缓存 → 不等待 GPS（模拟器永远等不到），直接 IP 定位
            ipGeoFallback();
        }
    }

    /**
     * Step 3: 逆地理编码（经纬度 → 城市名称）
     *
     * 双通道策略：
     *   通道 A: 系统 Geocoder.getFromLocation()
     *           → 国产 ROM（MIUI/ColorOS等）底层走百度地图服务
     *           → 中国大陆地址解析精度远高于国际 API
     *   通道 B: Nominatim（OpenStreetMap）作为兜底
     *           → 国际通用，无需 Play Services
     *
     * @param location 设备当前位置
     */
    private void reverseGeocodeThenFetch(final Location location) {
        progressBar.setVisibility(View.VISIBLE);
        isLocating = false;

        new Thread(new Runnable() {
            @Override
            public void run() {
                String cityName = null;

                // ----- 通道 A：系统 Geocoder（国内 ROM 走百度后端，精度最高）-----
                try {
                    Geocoder geocoder = new Geocoder(MainActivity.this, Locale.CHINA);
                    List<Address> addresses = geocoder.getFromLocation(
                            location.getLatitude(), location.getLongitude(), 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        Address addr = addresses.get(0);
                        // getLocality() = 城市名（如"南昌市"）
                        cityName = addr.getLocality();
                        if (cityName == null || cityName.isEmpty()) {
                            // 小城市可能只有区县级别
                            cityName = addr.getSubAdminArea();
                        }
                        if (cityName != null) {
                            cityName = cityName.replace("市", "")
                                    .replace("县", "").replace("区", "");
                        }
                    }
                } catch (Exception e) {
                    // Geocoder 不可用（无 Play Services 且 ROM 无替代后端）
                }

                // ----- 通道 B：Nominatim API（Geocoder 失败时的兜底）-----
                if (cityName == null || cityName.isEmpty()) {
                    try {
                        double lat = location.getLatitude();
                        double lon = location.getLongitude();
                        String url = "https://nominatim.openstreetmap.org/reverse"
                                + "?lat=" + lat + "&lon=" + lon
                                + "&format=json&accept-language=zh&zoom=10";
                        String jsonStr = httpGet(url);
                        JSONObject root = new JSONObject(jsonStr);
                        JSONObject address = root.optJSONObject("address");
                        if (address != null) {
                            cityName = address.optString("city", null);
                            if (cityName == null || cityName.isEmpty()) {
                                cityName = address.optString("town", null);
                            }
                            if (cityName == null || cityName.isEmpty()) {
                                cityName = address.optString("county", null);
                            }
                            if (cityName == null || cityName.isEmpty()) {
                                cityName = address.optString("state", null);
                            }
                            if (cityName != null) {
                                cityName = cityName.replace("市", "")
                                        .replace("县", "").replace("区", "");
                            }
                        }
                    } catch (Exception e) {
                        // Nominatim 也失败 → IP 降级
                    }
                }

                // ----- 判断结果 -----
                if (cityName == null || cityName.isEmpty() || cityName.length() <= 1) {
                    ipGeoFallback();
                    return;
                }

                final String finalCity = cityName;
                runOnUiThread(() -> {
                    etCity.setText(finalCity);
                    fetchWeather(finalCity);
                });
            }
        }).start();
    }

    /**
     * 降级策略 Layer 2: IP 地理位置定位（双源交叉验证）
     *
     * 问题：国内 ISP 大量使用 NAT 网关，出口 IP 可能定位到错误城市
     *       （如江西移动用户出口 IP 显示为北京西城区）。
     * 方案：同时查询国际 API（ip-api.com）和国内 API（太平洋 pconline），
     *       优先采信国内 API 的 city 级别结果，排除 district 级别误判。
     */
    private void ipGeoFallback() {
        isLocating = false;
        progressBar.setVisibility(View.VISIBLE);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // ===== 源 1：ip-api.com（国际，全球覆盖）=====
                    String cityFromAbroad = null;
                    try {
                        String json = httpGet("http://ip-api.com/json/?lang=zh-CN"
                                + "&fields=status,city,regionName,country");
                        JSONObject r = new JSONObject(json);
                        if ("success".equals(r.optString("status"))) {
                            cityFromAbroad = r.optString("city", null);
                            if (cityFromAbroad == null || cityFromAbroad.isEmpty()) {
                                cityFromAbroad = r.optString("regionName", null);
                            }
                        }
                    } catch (Exception ignored) { }

                    // ===== 源 2：太平洋 pconline（国内，对中国 IP 精度高）=====
                    String cityFromChina = null;
                    try {
                        // pconline 返回 GBK 编码的 JSON，需单独处理
                        String json = httpGetGBK(
                                "https://whois.pconline.com.cn/ipJson.jsp?json=true");
                        JSONObject r = new JSONObject(json);
                        cityFromChina = r.optString("city", null);
                        if (cityFromChina == null || cityFromChina.isEmpty()) {
                            cityFromChina = r.optString("pro", null);
                        }
                    } catch (Exception ignored) { }

                    // ===== 智能选优：排除区级误判，优先国内结果 =====
                    String detectedCity = selectBestCity(cityFromAbroad, cityFromChina);

                    if (detectedCity == null || detectedCity.isEmpty()) {
                        detectedCity = DEFAULT_CITY;
                    }

                    // 清理后缀
                    detectedCity = detectedCity.replace("市", "").replace("县", "");

                    // 查询天气
                    final String city = detectedCity;
                    String weatherJson = httpGetWeather(city);
                    WeatherData data = parseWeatherJson(city, weatherJson);

                    if (data.latitude != null && data.longitude != null) {
                        try {
                            String aqiJson = httpGetAQI(data.latitude, data.longitude);
                            parseAQIJson(data, aqiJson);
                        } catch (Exception e) {
                            data.aqiLevel = "暂无数据";
                            data.aqiIndex = "--";
                        }
                    }

                    final WeatherData result = data;
                    runOnUiThread(() -> {
                        etCity.setText(city);
                        Message msg = handler.obtainMessage(MSG_DATA_LOADED, result);
                        handler.sendMessage(msg);
                    });

                } catch (Exception e) {
                    String errorMsg = "自动定位失败，使用默认城市：" + DEFAULT_CITY;
                    runOnUiThread(() -> {
                        etCity.setText(DEFAULT_CITY);
                        Toast.makeText(MainActivity.this, errorMsg, Toast.LENGTH_SHORT).show();
                        fetchWeather(DEFAULT_CITY);
                    });
                }
            }
        }).start();
    }

    /**
     * 双源城市名择优算法
     *
     * 规则：
     *   - 纯区名（如"西城区"、"朝阳区"）不是城市，需要排除
     *   - 国内 API 对中国 IP 精度远高于国际 API，国内有效时优先采信
     *   - 两源一致 → 确认无误
     *   - 仅国际有效且非区名 → 采信国际
     *   - 仅国内有效 → 采信国内
     */
    private String selectBestCity(String abroad, String china) {
        boolean abroadValid = abroad != null && !abroad.isEmpty();
        boolean chinaValid = china != null && !china.isEmpty();
        boolean abroadIsDistrict = abroadValid && abroad.endsWith("区")
                && !abroad.contains("市");
        boolean chinaIsDistrict = chinaValid && china.endsWith("区")
                && !china.contains("市");

        // 两源都有效
        if (abroadValid && chinaValid) {
            if (!chinaIsDistrict) return china;     // 国内返回城市级 → 采信
            if (!abroadIsDistrict) return abroad;   // 国际返回城市级 → 采信
            return china;                           // 都是区级 → 随便（后续回退默认）
        }

        // 仅国内有效
        if (chinaValid) return chinaIsDistrict ? null : china;
        // 仅国际有效
        if (abroadValid) return abroadIsDistrict ? null : abroad;
        return null;
    }

    /**
     * HTTP GET 请求（GBK 编码响应）
     *
     * pconline 等国内老接口返回 GBK/GB2312 编码的 JSON，
     * 需要用 GBK 解码后才能正确解析中文城市名。
     */
    private String httpGetGBK(String urlStr) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "WeatherApp/1.0");

        BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), "GBK"));
        StringBuilder response = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            response.append(line);
        }
        reader.close();
        conn.disconnect();
        return response.toString();
    }

    // ==================== 天气查询入口 ====================

    /**
     * 【核心技术点 - 异步任务/多线程】
     *
     * 启动子线程执行网络请求，避免阻塞 UI 主线程。
     * 子线程内完成：
     *   1. HTTP GET 请求天气数据（wttr.in）
     *   2. JSON 解析天气数据
     *   3. 提取经纬度后请求 AQI 数据（Open-Meteo）
     *   4. JSON 解析 AQI 数据
     *   5. 封装 WeatherData 对象
     *   6. 通过 Handler 发送消息回主线程
     *
     * @param city 城市名称（支持中英文）
     */
    private void fetchWeather(final String city) {
        // 显示加载状态
        progressBar.setVisibility(View.VISIBLE);

        // 【关键】在 new Thread() 中执行网络操作，不在 UI 线程
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // ========== 第一步：请求 wttr.in 天气数据 ==========
                    String weatherJson = httpGetWeather(city);

                    // ========== 第二步：解析 JSON，提取所有天气字段 ==========
                    WeatherData data = parseWeatherJson(city, weatherJson);

                    // ========== 第三步：通过经纬度请求 AQI 数据 ==========
                    if (data.latitude != null && data.longitude != null) {
                        try {
                            String aqiJson = httpGetAQI(data.latitude, data.longitude);
                            parseAQIJson(data, aqiJson);
                        } catch (Exception e) {
                            // AQI 接口失败不影响主流程，设置默认值
                            data.aqiLevel = "暂无数据";
                            data.aqiIndex = "--";
                        }
                    } else {
                        data.aqiLevel = "暂无数据";
                        data.aqiIndex = "--";
                    }

                    // ========== 第四步：通过 Handler 发消息回主线程 ==========
                    Message msg = handler.obtainMessage(MSG_DATA_LOADED, data);
                    handler.sendMessage(msg);

                } catch (Exception e) {
                    // 异常信息通过 Handler 发送到主线程显示
                    String errorMsg = "获取天气失败：" + e.getMessage();
                    Message msg = handler.obtainMessage(MSG_ERROR, errorMsg);
                    handler.sendMessage(msg);
                }
            }
        }).start();  // ← 启动子线程
    }

    // ==================== HTTP 网络请求（在子线程中调用） ====================

    /**
     * HTTP GET 请求 wttr.in 天气接口
     *
     * 接口地址：https://wttr.in/{city}?format=j1&lang=zh
     * 返回完整的 JSON 格式天气数据，包含 current_condition、weather、nearest_area
     *
     * @param city 城市名称
     * @return JSON 字符串
     * @throws Exception 网络异常
     */
    private String httpGetWeather(String city) throws Exception {
        String encodedCity = URLEncoder.encode(city, "UTF-8");
        // wttr.in 免费天气API，无需API Key，支持中英文城市名
        String urlStr = "https://wttr.in/" + encodedCity + "?format=j1&lang=zh";
        return httpGet(urlStr);
    }

    /**
     * HTTP GET 请求 Open-Meteo 空气质量接口
     *
     * 接口地址：https://air-quality-api.open-meteo.com/v1/air-quality
     * 免费，无需 API Key，返回 european_aqi、PM2.5、PM10 等数据
     *
     * @param lat 纬度
     * @param lon 经度
     * @return JSON 字符串
     * @throws Exception 网络异常
     */
    private String httpGetAQI(String lat, String lon) throws Exception {
        String urlStr = "https://air-quality-api.open-meteo.com/v1/air-quality"
                + "?latitude=" + lat
                + "&longitude=" + lon
                + "&current=european_aqi,pm2_5,pm10";
        return httpGet(urlStr);
    }

    /**
     * 通用 HTTP GET 请求方法（统一处理 User-Agent、超时、编码）
     *
     * @param urlStr 请求 URL
     * @return 响应体字符串
     * @throws Exception 网络或 IO 异常
     */
    private String httpGet(String urlStr) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(15000);        // 连接超时 15 秒
        conn.setReadTimeout(15000);          // 读取超时 15 秒
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "WeatherApp/1.0 (Android Educational)");

        int responseCode = conn.getResponseCode();
        if (responseCode != HttpURLConnection.HTTP_OK) {
            throw new Exception("服务器返回错误，状态码: " + responseCode);
        }

        BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder response = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            response.append(line);
        }
        reader.close();
        conn.disconnect();

        return response.toString();
    }

    // ==================== JSON 解析（在子线程中调用） ====================

    /**
     * 【核心技术点 - JSON 解析】
     *
     * 完整解析 wttr.in 返回的 JSON 结构：
     * {
     *   "current_condition": [{ ... }],    // 实时天气
     *   "weather": [{ ... }, ...],         // 多日预报（含逐小时数据）
     *   "nearest_area": [{                 // 最近城市信息（含经纬度）
     *     "latitude": "...",
     *     "longitude": "...",
     *     "areaName": [{ "value": "..." }]
     *   }]
     * }
     *
     * @param city      用户输入的城市名
     * @param jsonStr   wttr.in 返回的 JSON 字符串
     * @return 解析后的 WeatherData 对象
     * @throws Exception JSON 解析异常
     */
    private WeatherData parseWeatherJson(String city, String jsonStr) throws Exception {
        JSONObject root = new JSONObject(jsonStr);
        WeatherData data = new WeatherData();
        data.cityName = city;

        // ----- 解析实时天气（current_condition 数组第一个元素） -----
        if (root.has("current_condition")) {
            JSONArray currentArray = root.getJSONArray("current_condition");
            if (currentArray.length() > 0) {
                JSONObject current = currentArray.getJSONObject(0);

                // 当前温度
                data.currentTemp = current.optString("temp_C", "--") + "°C";

                // 天气描述（取数组第一项）
                JSONArray weatherDescArr = current.optJSONArray("weatherDesc");
                if (weatherDescArr != null && weatherDescArr.length() > 0) {
                    data.weatherDesc = weatherDescArr.getJSONObject(0)
                            .optString("value", "--");
                } else {
                    data.weatherDesc = "--";
                }

                // 天气代码（用于图标映射）
                data.weatherCode = current.optString("weatherCode", "113");

                // 体感温度
                data.feelsLike = current.optString("FeelsLikeC", "--") + "°C";

                // 风速
                String windSpeedKm = current.optString("windspeedKmph", "--");
                data.windSpeed = windSpeedKm + " km/h";

                // 风向（16方位）
                data.windDir = current.optString("winddir16Point", "--");

                // 湿度
                data.humidity = current.optString("humidity", "--") + "%";

                // 气压
                data.pressure = current.optString("pressure", "--") + " hPa";

                // 能见度
                data.visibility = current.optString("visibility", "--") + " km";
            }
        }

        // ----- 解析最近城市经纬度（用于后续 AQI 查询） -----
        if (root.has("nearest_area")) {
            JSONArray areaArray = root.getJSONArray("nearest_area");
            if (areaArray.length() > 0) {
                JSONObject area = areaArray.getJSONObject(0);
                data.latitude = area.optString("latitude", null);
                data.longitude = area.optString("longitude", null);
            }
        }

        // ----- 解析多日天气预报（weather 数组） -----
        if (root.has("weather")) {
            JSONArray weatherArray = root.getJSONArray("weather");
            for (int i = 0; i < weatherArray.length(); i++) {
                JSONObject dayJson = weatherArray.getJSONObject(i);
                WeatherData.DailyForecast forecast = new WeatherData.DailyForecast();

                // 日期
                forecast.date = dayJson.optString("date", "--");

                // 计算星期几
                forecast.dayOfWeek = dateToWeekDay(forecast.date);

                // 最高/最低/平均温度
                forecast.maxTemp = dayJson.optString("maxtempC", "--") + "°";
                forecast.minTemp = dayJson.optString("mintempC", "--") + "°";
                forecast.avgTemp = dayJson.optString("avgtempC", "--") + "°";

                // 天气描述（取正午时段的天气描述作为当日代表）
                JSONArray hourly = dayJson.optJSONArray("hourly");
                if (hourly != null && hourly.length() > 0) {
                    // 取第 4 个时段（约中午）的天气描述
                    JSONObject midday = hourly.getJSONObject(
                            Math.min(4, hourly.length() - 1));
                    JSONArray hourDescArr = midday.optJSONArray("weatherDesc");
                    if (hourDescArr != null && hourDescArr.length() > 0) {
                        forecast.weatherDesc = hourDescArr.getJSONObject(0)
                                .optString("value", data.weatherDesc);
                    } else {
                        forecast.weatherDesc = data.weatherDesc;
                    }
                    forecast.weatherCode = midday.optString("weatherCode",
                            data.weatherCode);
                } else {
                    forecast.weatherDesc = data.weatherDesc;
                    forecast.weatherCode = data.weatherCode;
                }

                data.dailyForecasts.add(forecast);
            }
        }

        return data;
    }

    /**
     * 解析 Open-Meteo 空气质量接口返回的 JSON 数据
     *
     * 中国 AQI 标准 HJ 633-2012：
     *   以 PM2.5 浓度（μg/m³）分段线性插值计算出 IAQI 数值，
     *   再按数值区间映射为六档中文等级。不再使用欧洲 EAQI 指数。
     *
     * PM2.5 浓度 → IAQI 断点表：
     *   (0, 35]   →   0 ~  50    优
     *   (35, 75]  →  51 ~ 100    良
     *   (75, 115] → 101 ~ 150    轻度污染
     *   (115,150] → 151 ~ 200    中度污染
     *   (150,250] → 201 ~ 300    重度污染
     *   (250,500] → 301 ~ 500    严重污染
     */
    private void parseAQIJson(WeatherData data, String jsonStr) throws Exception {
        JSONObject root = new JSONObject(jsonStr);
        JSONObject current = root.optJSONObject("current");

        if (current == null) {
            data.aqiLevel = "暂无数据";
            data.aqiIndex = "--";
            return;
        }

        // PM2.5 浓度 —— 最影响人体感知的污染物，中国 AQI 核心指标
        double pm25 = current.optDouble("pm2_5", -1);
        if (pm25 >= 0) {
            data.pm25 = String.format(Locale.getDefault(), "%.1f µg/m³", pm25);
            // 用 PM2.5 浓度按中国标准计算 IAQI 数值和等级
            int cnAqi = calcCnAQIfromPM25(pm25);
            data.aqiIndex = String.valueOf(cnAqi);
            data.aqiLevel = cnAqiToCategory(cnAqi);
        } else {
            data.pm25 = "--";
            data.aqiIndex = "--";
            data.aqiLevel = "暂无数据";
        }

        // PM10
        double pm10 = current.optDouble("pm10", -1);
        data.pm10 = pm10 >= 0 ? String.format(Locale.getDefault(), "%.1f µg/m³", pm10) : "--";
    }

    /**
     * 中国 AQI（HJ 633-2012）PM2.5 单项 IAQI 计算
     *
     * 公式：IAQI = (IAQI_Hi - IAQI_Lo)/(BP_Hi - BP_Lo) * (C - BP_Lo) + IAQI_Lo
     * 其中 C = PM2.5 实测浓度
     */
    private int calcCnAQIfromPM25(double pm25) {
        double bpLo, bpHi, iaqiLo, iaqiHi;

        if (pm25 <= 35)        { bpLo = 0;   bpHi = 35;  iaqiLo = 0;   iaqiHi = 50;  }
        else if (pm25 <= 75)   { bpLo = 35;  bpHi = 75;  iaqiLo = 50;  iaqiHi = 100; }
        else if (pm25 <= 115)  { bpLo = 75;  bpHi = 115; iaqiLo = 100; iaqiHi = 150; }
        else if (pm25 <= 150)  { bpLo = 115; bpHi = 150; iaqiLo = 150; iaqiHi = 200; }
        else if (pm25 <= 250)  { bpLo = 150; bpHi = 250; iaqiLo = 200; iaqiHi = 300; }
        else if (pm25 <= 350)  { bpLo = 250; bpHi = 350; iaqiLo = 300; iaqiHi = 400; }
        else                   { bpLo = 350; bpHi = 500; iaqiLo = 400; iaqiHi = 500; }

        return (int) Math.round(
                (iaqiHi - iaqiLo) / (bpHi - bpLo) * (pm25 - bpLo) + iaqiLo);
    }

    /**
     * 中国 AQI 数值 → 六档中文等级
     *
     *   0 ~  50 → 优
     *  51 ~ 100 → 良
     * 101 ~ 150 → 轻度污染
     * 151 ~ 200 → 中度污染
     * 201 ~ 300 → 重度污染
     * 301 ~ 500 → 严重污染
     */
    private String cnAqiToCategory(int aqi) {
        if (aqi <= 50)  return "优";
        if (aqi <= 100) return "良";
        if (aqi <= 150) return "轻度污染";
        if (aqi <= 200) return "中度污染";
        if (aqi <= 300) return "重度污染";
        return "严重污染";
    }

    /**
     * 【核心技术点 - 主线程更新 UI】
     *
     * 此方法由 Handler.handleMessage() 在主线程中调用，
     * 将解析后的 WeatherData 各字段显示到对应控件上。
     * 严格在 UI 线程执行，符合 Android 线程安全规范。
     */
    private void updateUI(WeatherData data) {
        // 隐藏加载进度条
        progressBar.setVisibility(View.GONE);

        // ========== 更新实时天气区 ==========
        tvCityName.setText(data.cityName);
        tvCurrentTemp.setText(data.currentTemp != null ? data.currentTemp : "--°C");
        tvWeatherDesc.setText(data.weatherDesc != null ? data.weatherDesc : "--");
        tvFeelsLike.setText("体感 " + (data.feelsLike != null ? data.feelsLike : "--°C"));

        // ========== 更新今日详情区 ==========
        if (!data.dailyForecasts.isEmpty()) {
            WeatherData.DailyForecast today = data.dailyForecasts.get(0);
            tvDate.setText(formatToday(today.date, today.dayOfWeek));
            tvTempRange.setText(
                    (today.minTemp != null ? today.minTemp : "--") + " ~ "
                            + (today.maxTemp != null ? today.maxTemp : "--"));
        }

        tvWind.setText((data.windDir != null ? data.windDir : "--")
                + "  " + (data.windSpeed != null ? data.windSpeed : "--"));
        tvHumidity.setText(data.humidity != null ? data.humidity : "--");
        tvPressure.setText(data.pressure != null ? data.pressure : "--");
        tvVisibility.setText(data.visibility != null ? data.visibility : "--");

        // AQI 显示 （中国标准，基于 PM2.5 浓度计算）
        String aqiText = data.aqiLevel != null ? data.aqiLevel : "--";
        if (data.aqiIndex != null && !data.aqiIndex.equals("--")) {
            aqiText += "  " + data.aqiIndex;   // 如 "优 32"、"轻度污染 128"
        }
        tvAqiLevel.setText(aqiText);
        if (data.pm25 != null && !data.pm25.equals("--")) {
            tvAqiDetail.setText("PM2.5: " + data.pm25 + "  PM10: " + data.pm10);
        } else {
            tvAqiDetail.setText("");
        }

        // ========== 更新6天预报列表 ==========
        forecastList.clear();
        // 跳过今天（index 0），取未来 6 天
        int start = 1;
        int end = Math.min(data.dailyForecasts.size(), 7); // 最多取 6 天
        for (int i = start; i < end; i++) {
            forecastList.add(data.dailyForecasts.get(i));
        }
        forecastAdapter.notifyDataSetChanged();
    }

    // ==================== 工具方法 ====================

    /**
     * 将日期字符串转换为中文星期表示
     *
     * @param dateStr 日期，格式 YYYY-MM-DD
     * @return 中文星期，如"周一"，解析失败返回原字符串
     */
    private String dateToWeekDay(String dateStr) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date date = sdf.parse(dateStr);
            Calendar cal = Calendar.getInstance();
            cal.setTime(date);
            String[] weekDays = {"", "周日", "周一", "周二", "周三", "周四", "周五", "周六"};
            return weekDays[cal.get(Calendar.DAY_OF_WEEK)];
        } catch (Exception e) {
            return dateStr;
        }
    }

    /**
     * 格式化今天的日期显示
     *
     * @param dateStr 日期字符串
     * @param weekDay 星期几
     * @return "今天 YYYY-MM-DD 周一" 格式
     */
    private String formatToday(String dateStr, String weekDay) {
        if (dateStr == null) return "--";
        return "今天  " + dateStr + "  " + (weekDay != null ? weekDay : "");
    }

}
