package com.blacknyc.radar
import kotlinx.coroutines.*
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import java.net.URLEncoder
import java.time.OffsetDateTime
object TodayConditions {
 private fun read(url:String):String {
  val c=URL(url).openConnection()
  c.connectTimeout=8000;c.readTimeout=8000
  c.setRequestProperty("User-Agent","BlackNYCRadar/3.0 (https://github.com/railuys-hash/black-nyc-radar)")
  c.setRequestProperty("Accept","application/json")
  return c.getInputStream().bufferedReader().use{it.readText()}
 }
 suspend fun load(date:String):String=withContext(Dispatchers.IO){
  val weather=async{
   try{
    val point=JSONObject(read("https://api.weather.gov/points/40.765,-73.975")).getJSONObject("properties").getString("forecastHourly")
    val periods=JSONObject(read(point)).getJSONObject("properties").getJSONArray("periods")
    val now=OffsetDateTime.now()
    val p=(0 until periods.length()).map{periods.getJSONObject(it)}.first{OffsetDateTime.parse(it.getString("endTime")).isAfter(now)}
    "NWS forecast: "+p.getInt("temperature")+"°"+p.getString("temperatureUnit")+" · "+p.getString("shortForecast")+"\nForecast hour: "+p.getString("startTime")
   }catch(e:CancellationException){throw e}catch(_:Exception){"NWS forecast unavailable"}
  }
  val events=async{
   try{
    val filter="event_borough='Manhattan' AND start_date_time <= '"+date+"T23:59:59' AND end_date_time >= '"+date+"T00:00:00'"
    val u="https://data.cityofnewyork.us/resource/tvpp-9vvx.json?\$limit=15&\$order=start_date_time&\$where="+URLEncoder.encode(filter,"UTF-8")
    val a=JSONArray(read(u))
    val rows=(0 until a.length()).map{a.getJSONObject(it)}.joinToString("\n"){it.optString("event_name")+" · "+it.optString("event_location").take(100)+" · "+it.optString("start_date_time").take(16)}
    "NYC permitted events (up to 15; permit times may include setup):\n"+if(rows.isBlank())"No matching permits returned." else rows
   }catch(e:CancellationException){throw e}catch(_:Exception){"NYC event feed unavailable"}
  }
  weather.await()+"\n\n"+events.await()+"\n\nTraffic: open 511NY for current conditions. Not included in historical ranking.\nFetched "+OffsetDateTime.now().toString().take(16)
 }
}
