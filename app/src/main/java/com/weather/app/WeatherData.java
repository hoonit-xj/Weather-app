package com.weather.app;

import java.util.ArrayList;
import java.util.List;

/**
 * 天气数据模型类
 * ================
 * 用于存储从网络接口（wttr.in + Open-Meteo AQI）解析后的完整天气信息。
 * 所有字段由 MainActivity 中的 JSON 解析逻辑填充，
 * 然后通过 Handler 传递给 UI 线程进行界面更新。
 */
public class WeatherData {

    // ==================== 城市信息 ====================
    /** 城市名称（用户输入） */
    public String cityName;
    /** 纬度（从 wttr.in nearest_area 提取，用于 AQI 查询） */
    public String latitude;
    /** 经度 */
    public String longitude;

    // ==================== 实时天气（current_condition） ====================
    /** 当前温度，格式：数字°C */
    public String currentTemp;
    /** 天气描述，如"晴"、"多云"等 */
    public String weatherDesc;
    /** 天气代码（wttr.in weatherCode），用于映射图标 */
    public String weatherCode;
    /** 体感温度 */
    public String feelsLike;
    /** 风速，含单位 */
    public String windSpeed;
    /** 风向，如"N"、"NW"等 */
    public String windDir;
    /** 湿度百分比 */
    public String humidity;
    /** 气压，含单位 */
    public String pressure;
    /** 能见度，含单位 */
    public String visibility;

    // ==================== 空气质量（Open-Meteo Air Quality API） ====================
    /** AQI 等级文字：优/良/轻度污染/中度污染/重度污染/严重污染 */
    public String aqiLevel;
    /** AQI 数值索引 */
    public String aqiIndex;
    /** PM2.5 浓度 */
    public String pm25;
    /** PM10 浓度 */
    public String pm10;

    // ==================== 多日预报 ====================
    /** 未来天气预报列表（第0项为今天，第1~6项为未来6天） */
    public List<DailyForecast> dailyForecasts = new ArrayList<>();

    /**
     * 单日天气预报子模型
     */
    public static class DailyForecast {
        /** 日期，格式 YYYY-MM-DD */
        public String date;
        /** 星期几（中文：周一~周日） */
        public String dayOfWeek;
        /** 最高温度 */
        public String maxTemp;
        /** 最低温度 */
        public String minTemp;
        /** 平均温度 */
        public String avgTemp;
        /** 天气描述 */
        public String weatherDesc;
        /** 天气代码 */
        public String weatherCode;
    }
}
