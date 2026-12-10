package com.blacknyc.radar
import kotlinx.coroutines.*
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.Duration
object TodayConditions {
 data class Result(val text:String,val status:Map<String,String>)
 private fun read(url:String):String {
  val c=URL(url).openConnection()
  c.connectTimeout=8000;c.readTimeout=8000;c.useCaches=false;c.setRequestProperty("Cache-Control","no-cache")
  c.setRequestProperty("User-Agent","BlackNYCRadar/3.2 (https://github.com/railuys-hash/black-nyc-radar)")
  c.setRequestProperty("Accept","application/json")
  return c.getInputStream().bufferedReader().use{it.readText()}
 }
 suspend fun load(date:String):Result=withContext(Dispatchers.IO){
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
  val traffic=async{
   try{
    val now=LocalDateTime.now(ZoneId.of("America/New_York"))
    val filter="borough='Manhattan' AND data_as_of >= '"+now.minusMinutes(30).toString()+"'"
    val u="https://data.cityofnewyork.us/resource/i4gi-tjb9.json?\$select=link_name,link_id,speed,data_as_of,status&\$limit=500&\$order=data_as_of%20DESC&\$where="+URLEncoder.encode(filter,"UTF-8")
    val a=JSONArray(read(u))
    val valid=(0 until a.length()).map{a.getJSONObject(it)}.filter{r->
     val speed=r.optString("speed").toDoubleOrNull()
     val age=Duration.between(LocalDateTime.parse(r.getString("data_as_of")),now).toMinutes()
     speed!=null&&speed>0&&speed<=100&&age in 0..30
    }.distinctBy{it.optString("link_id")}
    if(valid.isEmpty())"NYC DOT traffic: no fresh valid sensor readings (last 30 min)"
    else "NYC DOT traffic • slowest recent monitored roads:\n"+valid.sortedBy{it.getString("speed").toDouble()}.take(5).joinToString("\n"){it.optString("link_name")+" · "+it.optString("speed")+" mph · "+it.optString("data_as_of").take(16)}
   }catch(e:CancellationException){throw e}catch(_:Exception){"NYC DOT traffic feed unavailable"}
  }
  val wx=weather.await();val tr=traffic.await();val ev=events.await()
  Result(wx+"\n\n"+tr+"\n\n"+ev+"\n\nTraffic covers monitored roads only; conditions not included in historical score.\nChecked "+OffsetDateTime.now().toString().take(16),mapOf(
   "Weather" to if(wx.startsWith("NWS forecast:"))"OK" else "Unavailable",
   "Events" to if(ev.startsWith("NYC permitted events"))"OK" else "Unavailable",
   "Traffic" to if(tr.startsWith("NYC DOT traffic •"))"OK" else if(tr.contains("no fresh valid"))"No fresh readings" else "Unavailable"
  ))
 }
}
