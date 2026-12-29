# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in the SDK tools.

# Weather App - 保留天气数据模型类（反射/序列化需要）
-keep class com.weather.app.WeatherData { *; }
-keep class com.weather.app.WeatherData$DailyForecast { *; }
