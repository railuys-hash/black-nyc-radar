package com.blacknyc.radar

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.*
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.*
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.time.*
import java.util.Locale

class MainActivity : Activity() {
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
 private val navy=Color.rgb(16,35,45); private val ink=Color.rgb(21,43,53)
 private val green=Color.rgb(8,122,99); private val muted=Color.rgb(90,109,119)
 private val bg=Color.rgb(240,244,245)
 private lateinit var voice:RadarVoiceAssistant
 private lateinit var map:MapView
 private lateinit var gpsLabel:TextView
 private lateinit var dataLabel:TextView
 private lateinit var timeLabel:TextView
 private lateinit var bestTitle:TextView
 private lateinit var bestDetail:TextView
 private lateinit var results:LinearLayout
 private lateinit var navButton:TextView
 private var selected:Ranked?=null
 private var rows=listOf<Ranked>()
 private var data=JSONObject()
 private var fix:Location?=null
 private var hour=0; private var day=1
 private var live=true; private var west=false; private var provider="all"
 private var strategy=Strategy.PREMIUM
 private lateinit var strategyLabel:TextView
 private lateinit var briefLabel:TextView
 private var boundaries=JSONObject()
 private var conditions="Conditions not loaded"
 private var waitingSince=0L
 private var lastSyncAttempt=0L
 private var syncing=false
 private lateinit var syncLabel:TextView
 private val syncSources=listOf("TLC","Weather","Events","Traffic")
 private val sourceStatus=mutableMapOf<String,String>()
 private fun syncTime(ms:Long)=if(ms==0L)"Never" else java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm:ss a",Locale.US).format(Instant.ofEpochMilli(ms).atZone(ZoneId.of("America/New_York")))
 private fun lastSuccess(key:String)=getSharedPreferences("sync",0).getLong(key,0L)
 private fun markSuccess(key:String){getSharedPreferences("sync",0).edit().putLong(key,System.currentTimeMillis()).apply()}
 private fun updateSyncLabel(){
  val ok=syncSources.all{sourceStatus[it]=="OK"}
  val state=if(syncing)"Syncing…" else if(ok)"All sources OK" else "Check sources"
  syncLabel.text="Last successful sync: "+syncTime(lastSuccess("all"))+" ET · "+state
  syncLabel.setTextColor(if(!syncing&&ok)green else muted)
 }
 private fun showSync(){
  val detail=syncSources.joinToString("\n\n"){key->key+": "+(sourceStatus[key]?:"Not checked")+"\nLast success: "+syncTime(lastSuccess(key))+" ET"}
  AlertDialog.Builder(this).setTitle("Data sync status").setMessage(detail+"\n\nTLC: historical published months, not live requests.").setPositiveButton("Refresh now"){_,_->scope.launch{syncAll()}}.setNegativeButton("Close",null).show()
 }
 private suspend fun syncAll(){
  if(syncing)return
  syncing=true;lastSyncAttempt=SystemClock.elapsedRealtime();syncSources.forEach{sourceStatus[it]="Checking…"};updateSyncLabel()
  try{
   coroutineScope{val history=async{refresh()};val publicData=async{loadConditions()};history.await();publicData.await()}
   if(syncSources.all{sourceStatus[it]=="OK"})markSuccess("all")
  }finally{syncing=false;updateSyncLabel()}
 }
 private var spanish=false; private var active=false; private var tracking=false
 private var recenter=true; private var requested=false
 private var pinnedZone:String?=null
 private var busy=false
 private var assistantDialog:AlertDialog?=null
 private var answerView:TextView?=null; private var questionView:EditText?=null
 private val handler=Handler(Looper.getMainLooper())
 private lateinit var lm:LocationManager
 private lateinit var fused:FusedLocationProviderClient
 private val now get()=ZonedDateTime.now(ZoneId.of("America/New_York"))
 private val tick=object:Runnable{override fun run(){if(fix!=null&&System.currentTimeMillis()-fix!!.time>120000){fix=null;gpsLabel.text="GPS signal stale";render()};if(live&&(hour!=now.hour||day!=now.dayOfWeek.value)){setNow();render()} else updateTime(); if(active){if(SystemClock.elapsedRealtime()-lastSyncAttempt>=600000L)scope.launch{syncAll()};handler.postDelayed(this,30000)}}}
 private val locationCallback=object:LocationCallback(){override fun onLocationResult(result:LocationResult){result.lastLocation?.let{accept(it)}}}
 private val nativeListener=object:LocationListener{
  override fun onLocationChanged(location:Location){accept(location)}
  override fun onProviderEnabled(provider:String){}
  override fun onProviderDisabled(provider:String){}
  override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?){}
 }
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 private fun shape(color:Int,r:Int=14)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
 private fun text(s:String,size:Float=14f,color:Int=ink,bold:Boolean=false)=TextView(this).apply{
  this.text=s;textSize=size;setTextColor(color);if(bold)setTypeface(null,Typeface.BOLD);gravity=Gravity.CENTER_VERTICAL
 }
 private fun action(s:String,fill:Int=green,fg:Int=Color.WHITE,fn:()->Unit)=text(s,14f,fg,true).apply{
  background=shape(fill,12);gravity=Gravity.CENTER;setPadding(dp(12),dp(10),dp(12),dp(10));minHeight=dp(48);isClickable=true;isFocusable=true;setOnClickListener{fn()}
 }
 private fun LinearLayout.addBlock(v:View,h:Int=-2,margin:Int=0){addView(v,LinearLayout.LayoutParams(-1,if(h>0)dp(h) else h).apply{topMargin=dp(margin)})}
 private fun LinearLayout.horizontal()=LinearLayout(this@MainActivity).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
 private fun LinearLayout.weighted(v:View,w:Float=1f){addView(v,LinearLayout.LayoutParams(0,-2,w).apply{marginEnd=dp(6)})}
 private fun setNow(){hour=now.hour;day=now.dayOfWeek.value;live=true}
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState);setNow();voice=RadarVoiceAssistant(this);lm=getSystemService(LOCATION_SERVICE) as LocationManager;fused=LocationServices.getFusedLocationProviderClient(this)
  spanish=getPreferences(0).getBoolean("spanish",false)
  val config=Configuration.getInstance()
  config.load(this,getSharedPreferences("osm",0));config.userAgentValue="BlackNYCRadar/3.2 (https://github.com/railuys-hash/black-nyc-radar)"
  config.osmdroidBasePath=File(cacheDir,"osm");config.osmdroidTileCache=File(cacheDir,"osm/tiles")
  config.tileFileSystemCacheMaxBytes=160L*1024*1024;config.tileFileSystemCacheTrimBytes=120L*1024*1024
  config.tileDownloadThreads=2.toShort()
  val root=LinearLayout(this).apply{orientation=1;setBackgroundColor(bg)}
  root.setOnApplyWindowInsetsListener{v,i->if(Build.VERSION.SDK_INT>=30){val a=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(a.left,a.top,a.right,a.bottom)}else{@Suppress("DEPRECATION") v.setPadding(0,i.systemWindowInsetTop,0,i.systemWindowInsetBottom)};i}
  if(Build.VERSION.SDK_INT<35){window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION}
  setContentView(root)
  val header=LinearLayout(this).apply{orientation=1;setBackgroundColor(navy);setPadding(dp(16),dp(10),dp(16),dp(12))}
  val top=header.horizontal()
  val brand=LinearLayout(this).apply{orientation=1;addBlock(text("BLACK NYC RADAR",20f,Color.WHITE,true));addBlock(text("BLACK / SUV  ·  MANHATTAN",11f,Color.rgb(123,224,188),true))}
  top.weighted(brand,1.5f);top.addView(action("Ask Radar 🎙",green){showAssistant()},LinearLayout.LayoutParams(-2,dp(48)))
  header.addBlock(top)
  val info=header.horizontal();gpsLabel=text("Location: locating…",12f,Color.WHITE);info.weighted(gpsLabel)
  info.addView(action("Locate me",Color.rgb(39,61,73)){recenter=true;startLocation(true);fix?.let{center(it)}},LinearLayout.LayoutParams(-2,dp(48)))
  header.addBlock(info,margin=4);root.addBlock(header)
  val controls=LinearLayout(this).apply{orientation=1;setPadding(dp(12),dp(8),dp(12),dp(8))}
  val filters=controls.horizontal()
  timeLabel=action("Now",Color.WHITE,ink){showTime()};filters.weighted(timeLabel,1.4f)
  val platform=action("Uber + Lyft",Color.WHITE,ink){val labels=arrayOf("Uber + Lyft","Uber","Lyft");AlertDialog.Builder(this).setTitle("Trip history source").setItems(labels){_,i->provider=listOf("all","uber","lyft")[i];(itPlatform as TextView).text=labels[i];render()}.show()}
  itPlatform=platform;filters.weighted(platform,1f)
  val side=action("All areas",Color.WHITE,ink){west=!west;(itSide as TextView).text=if(west)"West Side" else "All areas";render()};itSide=side;filters.weighted(side)
  controls.addBlock(filters)
  val tools=controls.horizontal()
  strategyLabel=action("Premium",navy){showStrategy()};tools.weighted(strategyLabel)
  tools.weighted(action("Hourly",Color.WHITE,ink){showHourly()})
  tools.weighted(action("Today",Color.WHITE,ink){showConditions()})
  controls.addBlock(tools,margin=4)
  briefLabel=text("Conditions: loading…",11f,muted);controls.addBlock(briefLabel,margin=3)
  dataLabel=text("Loading historical trips…",11f,muted);controls.addBlock(dataLabel,margin=4)
  syncLabel=text("",11f,muted,true).apply{setOnClickListener{showSync()};isFocusable=true};controls.addBlock(syncLabel,margin=3);updateSyncLabel();root.addBlock(controls)
  val frame=FrameLayout(this)
  map=MapView(this).apply{
   setTileSource(XYTileSource("OSMStandard",0,19,256,".png",arrayOf("https://tile.openstreetmap.org/"),"© OpenStreetMap contributors"))
   setMultiTouchControls(true);setBuiltInZoomControls(false);setMinZoomLevel(10.0);setMaxZoomLevel(19.0)
   controller.setZoom(12.0);controller.setCenter(GeoPoint(40.765,-73.975))
   contentDescription="Interactive Manhattan street map"
  }
  frame.addView(map,FrameLayout.LayoutParams(-1,-1))
  val overview=action("Manhattan",Color.WHITE,ink){map.controller.setZoom(12.0);map.controller.animateTo(GeoPoint(40.765,-73.975))}
  frame.addView(overview,FrameLayout.LayoutParams(-2,dp(48),Gravity.TOP or Gravity.END).apply{setMargins(dp(8),dp(8),dp(8),dp(8))})
  val credits=text("© OpenStreetMap contributors",10f,ink).apply{setPadding(dp(5),dp(2),dp(5),dp(2));setBackgroundColor(0xEEFFFFFF.toInt());setOnClickListener{open("https://www.openstreetmap.org/copyright")}}
  frame.addView(credits,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.END))
  val legend=text("  RED: top · AMBER: mid · GREEN: lower  ",10f,ink,true).apply{background=shape(Color.WHITE,5);setPadding(dp(4),dp(4),dp(4),dp(4))}
  frame.addView(legend,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.START).apply{setMargins(dp(5),0,0,dp(5))})
  root.addView(frame,LinearLayout.LayoutParams(-1,0,1f))
  val panel=LinearLayout(this).apply{orientation=1;setPadding(dp(14),dp(10),dp(14),dp(12));background=shape(Color.WHITE,18)}
  panel.addBlock(text("RECOMMENDED POSITION",11f,green,true))
  bestTitle=text("Finding best area…",20f,ink,true);panel.addBlock(bestTitle)
  bestDetail=text("",13f,muted);panel.addBlock(bestDetail,margin=3)
  val links=panel.horizontal()
  navButton=action("Directions",green){selected?.let{navigate(it.zone)}};links.weighted(navButton)
  links.weighted(action("Compare zones",bg,ink){showZones()})
  panel.addBlock(links,margin=8)
  val wait=panel.horizontal()
  wait.weighted(action("Wait timer",bg,ink){showWait()})
  wait.weighted(action("Best now",bg,ink){showBestNow()})
  panel.addBlock(wait,margin=4)
  panel.addBlock(text("Historical trips + premium-location estimate. Not live Black demand.",11f,muted),margin=6)
  root.addBlock(panel)
  results=LinearLayout(this)
  try{boundaries=JSONObject(assets.open("zones.json").bufferedReader().use{it.readText()})}catch(_:Exception){}
  try{data=JSONObject(assets.open("radar.json").bufferedReader().use{it.readText()})}catch(_:Exception){}
  try{val cached=JSONObject(getSharedPreferences("radar",0).getString("data","{}")?:"{}");if(cached.optInt("schema",1)>=data.optInt("schema",1)&&cached.optString("months")>=data.optString("months")&&cached.has("counts"))data=cached}catch(_:Exception){}
  render()
 }
 private lateinit var itPlatform:View
 private lateinit var itSide:View
 private fun open(url:String){try{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}catch(_:Exception){Toast.makeText(this,"No browser available",Toast.LENGTH_LONG).show()}}
 private fun navigate(z:Zone){open("https://www.google.com/maps/dir/?api=1&destination="+Uri.encode(z.point+", Manhattan, NY")+"&travelmode=driving")}
 private fun showTime(){val options=arrayOf("Now — automatic","Choose day and hour");AlertDialog.Builder(this).setTitle("Time window (New York)").setItems(options){_,i->
  if(i==0){setNow();render()}else{
   val p=LinearLayout(this).apply{orientation=1;setPadding(dp(20),dp(12),dp(20),dp(12))}
   val days=Spinner(this);days.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"));days.setSelection(day-1);p.addBlock(days)
   val hours=Spinner(this);hours.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,(0..23).map{String.format(Locale.US,"%02d:00",it)});hours.setSelection(hour);p.addBlock(hours)
   AlertDialog.Builder(this).setTitle("Historical forecast").setView(p).setPositiveButton("Apply"){_,_->day=days.selectedItemPosition+1;hour=hours.selectedItemPosition;live=false;render()}.setNegativeButton("Cancel",null).show()
  }}.show()}
 private fun updateTime(){timeLabel.text=(if(live)"Now · " else DayOfWeek.of(day).name.take(3)+" · ")+String.format(Locale.US,"%02d:00",hour)}
 private suspend fun refresh(){
  try{val json=withContext(Dispatchers.IO){val c=URL("https://raw.githubusercontent.com/railuys-hash/black-nyc-radar/main/data/radar.json").openConnection();c.connectTimeout=15000;c.readTimeout=15000;c.useCaches=false;c.setRequestProperty("Cache-Control","no-cache");JSONObject(c.getInputStream().bufferedReader().use{it.readText()})}
   require(json.optJSONObject("counts")!=null&&json.optString("months").isNotBlank())
   require(json.optInt("schema",1)>=data.optInt("schema",1)&&json.optString("months")>=data.optString("months"))
   data=json;getSharedPreferences("radar",0).edit().putString("data",data.toString()).apply()
   sourceStatus["TLC"]="OK";markSuccess("TLC")
  }catch(e:CancellationException){throw e}catch(_:Exception){sourceStatus["TLC"]="Unavailable · using saved history"}
  render()
 }
 private fun metric(name:String,d:Int=day,h:Int=hour,season:Boolean=false):Map<Int,Double>{
  val source=if(season)data.optJSONObject("seasonal") else data
  val obj=source?.optJSONObject(name)?.optJSONObject(provider)?.optJSONObject("$d-$h")?:return emptyMap()
  return obj.keys().asSequence().mapNotNull{k->k.toIntOrNull()?.let{it to obj.optDouble(k,0.0)}}.toMap()
 }
 private fun counts()=metric("counts")
 private fun rankings(d:Int=day,h:Int=hour)=RadarEngine.rank(metric("counts",d,h),h,d>=6,fix?.latitude,fix?.longitude,west,metric("airport",d,h),metric("long",d,h),metric("counts",d,h,true),strategy)
 private fun showStrategy(){
  val labels=arrayOf("Premium","Airport trips","Long trips (10+ mi)","Trip volume")
  AlertDialog.Builder(this).setTitle("Ranking focus").setItems(labels){_,i->strategy=Strategy.values()[i];strategyLabel.text=labels[i];pinnedZone=null;render()}.show()
 }
 private fun showHourly(){
  val list=LinearLayout(this).apply{orientation=1;setPadding(dp(16),dp(10),dp(16),dp(10))}
  for(h in 0..23){val top=rankings(day,h).firstOrNull()?:continue
   list.addBlock(action(String.format(Locale.US,"%02d:00  •  %s",h,top.zone.name),bg,ink){hour=h;live=false;pinnedZone=null;render();hourDialog?.dismiss()},margin=4)}
  val scroll=ScrollView(this);scroll.addView(list)
  hourDialog=AlertDialog.Builder(this).setTitle("Hourly outlook • "+DayOfWeek.of(day)).setView(scroll).setNegativeButton("Close",null).create();hourDialog?.show()
 }
 private var hourDialog:AlertDialog?=null
 private fun showWait(){
  if(waitingSince==0L){waitingSince=SystemClock.elapsedRealtime();handler.postDelayed(waitNotice,900000L);Toast.makeText(this,"15-minute wait timer started (app must stay open)",Toast.LENGTH_LONG).show()}
  else {val mins=(SystemClock.elapsedRealtime()-waitingSince)/60000
   AlertDialog.Builder(this).setTitle("Wait timer").setMessage("Waiting for "+mins+" min. Top alternative: "+(rows.firstOrNull{it.zone!=selected?.zone}?.zone?.name?:"Unavailable")+". No live driver supply data.").setPositiveButton("Reset"){_,_->waitingSince=0;handler.removeCallbacks(waitNotice)}.setNegativeButton("Keep running",null).show()}
 }
 private val waitNotice=Runnable{if(active&&waitingSince>0){val a=rows.firstOrNull{it.zone!=selected?.zone};Toast.makeText(this,"15 min elapsed. Consider "+(a?.zone?.name?:"another nearby area"),Toast.LENGTH_LONG).show()}}
 private suspend fun loadConditions(){
  val result=TodayConditions.load(now.toLocalDate().toString())
  conditions=result.text
  result.status.forEach{(key,value)->sourceStatus[key]=value;if(value=="OK")markSuccess(key)}
  briefLabel.text=conditions.lineSequence().firstOrNull()?:"Conditions unavailable"
 }
 private fun showConditions(){
  val body=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(10),dp(18),dp(10))}
  body.addBlock(text(conditions,14f))
  body.addBlock(action("NYC traffic map",bg,ink){open("https://511ny.org/")},margin=8)
  body.addBlock(action("NYC permitted events",bg,ink){open("https://data.cityofnewyork.us/d/tvpp-9vvx")},margin=5)
  body.addBlock(action("Weather forecast",bg,ink){open("https://www.weather.gov/okx/")},margin=5)
  val scroll=ScrollView(this);scroll.addView(body)
  AlertDialog.Builder(this).setTitle("Today • public conditions").setView(scroll).setPositiveButton("Refresh"){_,_->scope.launch{syncAll()}}.setNegativeButton("Close",null).show()
 }
 private fun rankColor(rank:Int)=if(rank<=3)Color.rgb(184,43,50) else if(rank<=8)Color.rgb(174,109,12) else green
 private fun ring(a:JSONArray):List<GeoPoint> = (0 until a.length()).map{val p=a.getJSONArray(it);GeoPoint(p.getDouble(1),p.getDouble(0))}
 private fun drawBoundaries(){
  rows.forEachIndexed{i,r->
   val color=rankColor(i+1)
   r.zone.ids.forEach{id->
    val polys=boundaries.optJSONArray(id.toString())?:return@forEach
    for(j in 0 until polys.length()){
     val rings=polys.getJSONArray(j)
     if(rings.length()==0)continue
     try{
      val poly=Polygon()
      poly.setPoints(ring(rings.getJSONArray(0)))
      if(rings.length()>1)poly.setHoles((1 until rings.length()).map{ring(rings.getJSONArray(it))})
      poly.fillPaint.color=Color.argb(75,Color.red(color),Color.green(color),Color.blue(color))
      poly.outlinePaint.color=Color.argb(165,Color.red(color),Color.green(color),Color.blue(color))
      poly.outlinePaint.strokeWidth=dp(1).toFloat()
      poly.setOnClickListener{_,_,_->pinnedZone=r.zone.name;select(r);true}
      map.overlays.add(poly)
     }catch(_:Exception){}
    }
   }
  }
 }
 private fun markerIcon(rank:Int,location:Boolean=false):BitmapDrawable{
  val n=dp(if(location)30 else 32);val b=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);val c=Canvas(b);val p=Paint(3)
  p.color=Color.WHITE;c.drawCircle(n/2f,n/2f,n/2f-dp(1),p)
  p.color=if(location)Color.rgb(32,111,230) else rankColor(rank)
  c.drawCircle(n/2f,n/2f,n/2f-dp(3),p)
  if(location){p.color=Color.WHITE;c.drawCircle(n/2f,n/2f,dp(4).toFloat(),p)}else{p.color=Color.WHITE;p.textAlign=Paint.Align.CENTER;p.typeface=Typeface.DEFAULT_BOLD;p.textSize=dp(12).toFloat();c.drawText(rank.toString(),n/2f,n/2f-(p.ascent()+p.descent())/2f,p)}
  return BitmapDrawable(resources,b)
 }
 private fun render(){
  if(!::map.isInitialized)return
  rows=rankings()
  dataLabel.text=if(counts().isEmpty())"No TLC history • heuristic only" else "TLC historical · "+data.optString("months").replace(","," / ")+(if(data.has("seasonal_month"))" • seasonal "+data.optString("seasonal_month") else " • no seasonal history")
  updateTime();map.overlays.clear();drawBoundaries()
  rows.asReversed().forEach{r->val rank=rows.indexOf(r)+1;val m=Marker(map);m.position=GeoPoint(r.zone.lat,r.zone.lon);m.setAnchor(Marker.ANCHOR_CENTER,Marker.ANCHOR_CENTER);m.icon=markerIcon(rank);m.title=r.zone.name;m.setOnMarkerClickListener{_,_->pinnedZone=r.zone.name;select(r);true};map.overlays.add(m)}
  fix?.let{val m=Marker(map);m.position=GeoPoint(it.latitude,it.longitude);m.setAnchor(Marker.ANCHOR_CENTER,Marker.ANCHOR_CENTER);m.icon=markerIcon(0,true);m.title="Your location";map.overlays.add(m)}
  map.invalidate();(rows.firstOrNull{it.zone.name==pinnedZone}?:rows.firstOrNull())?.let{select(it)}
 }
 private fun showBestNow(){
  pinnedZone=null
  setNow()
  recenter=false
  render()
  val best=rows.firstOrNull()
  if(best==null){
   selected=null
   bestTitle.text="No recommendation available"
   bestDetail.text="Try a different filter or refresh later."
   Toast.makeText(this,"No matching area",Toast.LENGTH_SHORT).show()
   return
  }
  map.controller.stopAnimation(false)
  map.controller.setZoom(14.0)
  map.controller.setCenter(GeoPoint(best.zone.lat,best.zone.lon))
  map.invalidate()
  Toast.makeText(this,"Best now: "+best.zone.name,Toast.LENGTH_SHORT).show()
 }
 private fun select(r:Ranked){selected=r;val rank=rows.indexOf(r)+1;bestTitle.text="#$rank  "+r.zone.name
  val v=r.trips?.let{String.format(Locale.US,"%.0f historical pickups/hr",it)}?:"No historical count"
  val d=r.km?.let{String.format(Locale.US," · %.1f mi away (straight line)",it/1.609344)}?:""
  bestDetail.text=r.zone.point+"\n"+v+d+"\n"+(r.airport?.let{String.format(Locale.US,"%.1f airport/hr",it)}?:"Airport data unavailable")+" · "+(r.longTrips?.let{String.format(Locale.US,"%.1f long/hr",it)}?:"Long data unavailable")
 }
 private fun showZones(){val body=LinearLayout(this).apply{orientation=1;setPadding(dp(12),dp(8),dp(12),dp(8))};val scroll=ScrollView(this);scroll.addView(body)
  val dialog=AlertDialog.Builder(this).setTitle("Compare Manhattan areas").setView(scroll).setNegativeButton("Close",null).create()
  rows.forEachIndexed{i,r->val v=r.trips?.let{String.format(Locale.US,"%.0f pickups/hr",it)}?:"No historical count";val dist=r.km?.let{String.format(Locale.US," • %.1f mi",it/1.609344)}?:"";body.addBlock(action("${i+1}. ${r.zone.name}\n$v$dist",bg,ink){pinnedZone=r.zone.name;select(r);map.controller.setZoom(14.0);map.controller.animateTo(GeoPoint(r.zone.lat,r.zone.lon));dialog.dismiss()},margin=5)};dialog.show()
 }
 private fun hasLocation()=checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
 private fun center(l:Location){map.controller.setZoom(15.0);map.controller.animateTo(GeoPoint(l.latitude,l.longitude));recenter=false}
 private fun accept(l:Location){if(!active)return;if(System.currentTimeMillis()-l.time>120000)return
  val old=fix;if(old!=null&&(l.time<old.time-10000||(l.time-old.time<15000&&l.accuracy>old.accuracy*2)))return
  fix=l;gpsLabel.text="GPS active · ±"+l.accuracy.toInt()+" m";render();if(recenter)center(l)
 }
 @Suppress("MissingPermission")
 private fun startLocation(prompt:Boolean){
  if(!hasLocation()){
   gpsLabel.text="Location permission required"
   if(prompt&&!requested){requested=true;requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),9)}
   else if(prompt&&requested){AlertDialog.Builder(this).setTitle("Enable location").setMessage("Allow location while using the app in Android settings.").setPositiveButton("Settings"){_,_->startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+packageName)))}.setNegativeButton("Cancel",null).show()}
   return
  }
  if(!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)&&!lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)){
   gpsLabel.text="Location is turned off"
   if(prompt)startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));return
  }
  if(tracking)return;tracking=true;gpsLabel.text=if(fix==null)"Locating…" else "GPS active · ±"+fix!!.accuracy.toInt()+" m"
  try{
   lm.getProviders(true).forEach{p->if(p==LocationManager.GPS_PROVIDER||p==LocationManager.NETWORK_PROVIDER){try{lm.getLastKnownLocation(p)?.let{accept(it)};lm.requestLocationUpdates(p,3500L,10f,nativeListener,mainLooper)}catch(_:Exception){}}}
  }catch(_:Exception){}
  try{
   val req=LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY,4000L).setMinUpdateIntervalMillis(2000L).setMinUpdateDistanceMeters(10f).build()
   fused.requestLocationUpdates(req,locationCallback,mainLooper).addOnFailureListener{if(active&&fix==null)gpsLabel.text="Waiting for device GPS…"}
  }catch(_:Exception){}
  handler.postDelayed({if(active&&fix==null)gpsLabel.text="No fix yet · move to open sky"},20000)
 }
 private fun stopLocation(){tracking=false;try{lm.removeUpdates(nativeListener)}catch(_:Exception){};try{fused.removeLocationUpdates(locationCallback)}catch(_:Exception){}}
 override fun onResume(){super.onResume();map.onResume();active=true;startLocation(!requested);scope.launch{syncAll()};handler.removeCallbacks(tick);handler.post(tick)}
 override fun onPause(){active=false;stopLocation();handler.removeCallbacks(tick);map.onPause();super.onPause()}
 override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==9){if(hasLocation())startLocation(false) else gpsLabel.text="Location denied · tap Locate me"}}
 private fun showAssistant(){
  if(assistantDialog?.isShowing==true)return
  val body=LinearLayout(this).apply{orientation=1;setPadding(dp(20),dp(10),dp(20),dp(12))}
  body.addBlock(text("Ask about the best area, waiting time or nearby alternatives. Use while parked.",14f,muted))
  val lang=action(if(spanish)"Voice: Español" else "Voice: English",bg,ink){spanish=!spanish;getPreferences(0).edit().putBoolean("spanish",spanish).apply();(voiceLang as TextView).text=if(spanish)"Voice: Español" else "Voice: English"};voiceLang=lang;body.addBlock(lang,margin=8)
  val input=EditText(this).apply{hint="Where should I position now?";setSingleLine(false);minLines=2;setTextColor(ink);setHintTextColor(muted)};questionView=input;body.addBlock(input)
  body.addBlock(action("🎙  Speak your question",green){try{startActivityForResult(voice.recognitionIntent(spanish),7)}catch(_:Exception){answerView?.text="Speech recognition unavailable. Type your question instead."}},margin=8)
  body.addBlock(action("Get recommendation",navy){ask(input.text.toString())},margin=6)
  body.addBlock(action("Check / enable on-device AI",bg,ink){scope.launch{answerView?.text="Checking Gemini Nano…";val ready=voice.prepareLocalModel();answerView?.text=if(ready)"On-device AI ready. Ask a question." else "AI unavailable on this device right now. Voice and basic recommendations still work."}},margin=6)
  val reply=text("Ready to help.",15f,ink);reply.setTextIsSelectable(true);answerView=reply;body.addBlock(reply,margin=12)
  val scroll=ScrollView(this);scroll.addView(body)
  assistantDialog=AlertDialog.Builder(this).setTitle("Radar voice copilot").setView(scroll).setNegativeButton("Close",null).create();assistantDialog?.show()
 }
 private lateinit var voiceLang:View
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==7&&resultCode==RESULT_OK){voice.transcript(data)?.let{if(assistantDialog?.isShowing!=true)showAssistant();questionView?.setText(it);ask(it)}}}
 private fun ask(q:String){if(q.isBlank()||busy)return;busy=true;answerView?.text="Checking radar…"
  val summary="New York day $day, hour $hour:00, source $provider, strategy $strategy. "+conditions+"; "+dataLabel.text+"; "+gpsLabel.text+". "+rows.take(10).joinToString("; "){r->r.zone.name+" at "+r.zone.point+(r.trips?.let{", %.0f historical pickups/hour".format(Locale.US,it)}?:"")+(r.airport?.let{", %.1f historical airport trips/hr".format(Locale.US,it)}?:"")+(r.longTrips?.let{", %.1f historical long trips/hr".format(Locale.US,it)}?:"")+(r.km?.let{", %.1f miles away".format(Locale.US,it/1.609344)}?:"")}
  val fallback=CopilotRules.reply(q,rows,spanish,fix!=null)
  scope.launch{try{val a=voice.answer(q,summary,fallback,spanish);answerView?.text=a.text+(if(a.usedLocalAi)"\n\nOn-device AI" else "\n\nRadar guidance (basic mode)");if(!voice.speak(a.text,spanish))answerView?.append("\nAudio unavailable; check Android text-to-speech settings.")}finally{busy=false}}
 }
 override fun onDestroy(){handler.removeCallbacksAndMessages(null);stopLocation();scope.cancel();voice.close();map.onDetach();super.onDestroy()}
}
