package com.weather.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 天气预报横向列表适配器
 * ======================
 * 用于在底部横向滚动列表中展示未来6天天气预报。
 * 每项显示：日期（周几）、天气图标（Emoji）、天气描述、温度范围。
 * <p>
 * 天气图标使用 Emoji 字符映射，根据 wttr.in 返回的 weatherCode 查找对应图标。
 */
public class ForecastAdapter
        extends RecyclerView.Adapter<ForecastAdapter.ViewHolder> {

    /** 预报数据列表 */
    private final List<WeatherData.DailyForecast> forecastList;

    /**
     * 天气代码 → Emoji 图标 映射表
     * wttr.in 的 weatherCode 到 Unicode Emoji 的对应关系
     */
    private static final Map<String, String> WEATHER_EMOJI = new HashMap<String, String>() {{
        put("113", "☀");   // 晴 / Sunny
        put("116", "⛅");   // 少云 / Partly Cloudy
        put("119", "☁");   // 多云 / Cloudy
        put("122", "☁");   // 阴 / Overcast
        put("143", "🌫");   // 薄雾 / Mist
        put("176", "🌦");   // 局部降雨 / Patchy rain possible
        put("179", "🌨");   // 局部降雪 / Patchy snow possible
        put("182", "🌨");   // 局部雨夹雪 / Patchy sleet possible
        put("185", "🌧");   // 局部冻雨 / Patchy freezing drizzle
        put("200", "⛈");   // 局部雷暴 / Thundery outbreaks
        put("227", "🌬");   // 吹雪 / Blowing snow
        put("230", "❄");   // 暴风雪 / Blizzard
        put("248", "🌫");   // 雾 / Fog
        put("260", "🌫");   // 冻雾 / Freezing fog
        put("263", "🌦");   // 局部小阵雨 / Patchy light drizzle
        put("266", "🌧");   // 小阵雨 / Light drizzle
        put("281", "🌧");   // 冻雨 / Freezing drizzle
        put("284", "🌧");   // 大冻雨 / Heavy freezing drizzle
        put("293", "🌦");   // 局部小雨 / Patchy light rain
        put("296", "🌧");   // 小雨 / Light rain
        put("299", "🌧");   // 间歇性中雨 / Moderate rain at times
        put("302", "🌧");   // 中雨 / Moderate rain
        put("305", "🌧");   // 间歇性大雨 / Heavy rain at times
        put("308", "🌧");   // 大雨 / Heavy rain
        put("311", "🌧");   // 小冻雨 / Light freezing rain
        put("314", "🌧");   // 中到大冻雨 / Moderate or heavy freezing rain
        put("317", "🌨");   // 小雨夹雪 / Light sleet
        put("320", "🌨");   // 中到大雨夹雪 / Moderate or heavy sleet
        put("323", "🌨");   // 局部小雪 / Patchy light snow
        put("326", "🌨");   // 小雪 / Light snow
        put("329", "❄");   // 局部中雪 / Patchy moderate snow
        put("332", "❄");   // 中雪 / Moderate snow
        put("335", "❄");   // 局部大雪 / Patchy heavy snow
        put("338", "❄");   // 大雪 / Heavy snow
        put("350", "🌨");   // 冰粒 / Ice pellets
        put("353", "🌦");   // 小阵雨 / Light rain shower
        put("356", "🌧");   // 中到大阵雨 / Moderate or heavy rain shower
        put("359", "🌧");   // 暴雨 / Torrential rain shower
        put("362", "🌨");   // 小雨夹雪阵雨 / Light sleet showers
        put("365", "🌨");   // 中到大雨夹雪阵雨 / Moderate or heavy sleet showers
        put("368", "🌨");   // 小雪阵雨 / Light snow showers
        put("371", "❄");   // 中到大雪阵雨 / Moderate or heavy snow showers
        put("374", "🌨");   // 小冰粒阵雨 / Light showers of ice pellets
        put("377", "🌨");   // 中到大冰粒阵雨 / Moderate or heavy showers of ice pellets
        put("386", "⛈");   // 局部雷阵雨 / Patchy light rain with thunder
        put("389", "⛈");   // 中到大雷阵雨 / Moderate or heavy rain with thunder
        put("392", "⛈");   // 局部雷阵雪 / Patchy light snow with thunder
        put("395", "⛈");   // 中到大雷阵雪 / Moderate or heavy snow with thunder
    }};

    public ForecastAdapter(List<WeatherData.DailyForecast> forecastList) {
        this.forecastList = forecastList;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_forecast, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        WeatherData.DailyForecast forecast = forecastList.get(position);

        // 日期（周几）
        holder.tvDate.setText(forecast.dayOfWeek != null ? forecast.dayOfWeek : forecast.date);

        // 天气图标（Emoji）
        holder.tvIcon.setText(getWeatherEmoji(forecast.weatherCode));

        // 天气描述（中文）
        holder.tvDesc.setText(forecast.weatherDesc != null ? forecast.weatherDesc : "--");

        // 温度范围
        holder.tvTemp.setText(
                (forecast.minTemp != null ? forecast.minTemp : "--") + " ~ "
                        + (forecast.maxTemp != null ? forecast.maxTemp : "--"));
    }

    @Override
    public int getItemCount() {
        return forecastList != null ? forecastList.size() : 0;
    }

    /**
     * 根据 wttr.in 天气代码获取对应 Emoji 图标
     *
     * @param code 天气代码（如 "113"=晴, "302"=中雨）
     * @return Emoji 字符，未知代码返回 ☀
     */
    private String getWeatherEmoji(String code) {
        if (code == null) return "☀";
        String emoji = WEATHER_EMOJI.get(code);
        return emoji != null ? emoji : "☀";
    }

    /**
     * ViewHolder：持有每个预报条目的子控件引用
     */
    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvDate;    // 日期
        TextView tvIcon;    // 天气图标
        TextView tvDesc;    // 天气描述
        TextView tvTemp;    // 温度范围

        ViewHolder(View itemView) {
            super(itemView);
            tvDate = itemView.findViewById(R.id.tv_forecast_date);
            tvIcon = itemView.findViewById(R.id.tv_forecast_icon);
            tvDesc = itemView.findViewById(R.id.tv_forecast_desc);
            tvTemp = itemView.findViewById(R.id.tv_forecast_temp);
        }
    }
}
