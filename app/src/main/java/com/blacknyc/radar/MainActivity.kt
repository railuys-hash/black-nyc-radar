package com.blacknyc.radar
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL
import java.time.ZonedDateTime
import java.time.ZoneId
import java.util.Locale

class MainActivity:Activity(){
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
 private lateinit var voice:RadarVoiceAssistant
 private lateinit var root:LinearLayout
 private lateinit var results:LinearLayout
 private lateinit var map:RadarMap
 private lateinit var status:TextView
 private lateinit var response:TextView
 private lateinit var query:EditText
 private var data=JSONObject()
 private var lat:Double?=null
 private var lon:Double?=null
 private var hour=0
 private var day=0
 private var provider="all"
 private var west=false
 private var rows=listOf<Ranked>()
 private var busy=false
 private val now get()=ZonedDateTime.now(ZoneId.of("America/New_York"))
 private fun label(s:String,size:Float=16f)=TextView(this).apply{text=s;textSize=size;setTextColor(Color.WHITE);setPadding(8,8,8,8)}
 private fun button(s:String,action:()->Unit)=Button(this).apply{text=s;setOnClickListener{action()}}
 override fun onCreate(saved:Bundle?){
  super.onCreate(saved); voice=RadarVoiceAssistant(this); hour=now.hour; day=now.dayOfWeek.value
  root=LinearLayout(this).apply{orientation=1;setPadding(16,36,16,24);setBackgroundColor(Color.rgb(13,25,35))}
  val scroll=ScrollView(this);scroll.addView(root);setContentView(scroll)
  root.addView(label("BLACK NYC RADAR",26f));root.addView(label("Manhattan · Black / Black SUV · orientación histórica"))
  status=label("Cargando datos…",13f);root.addView(status)
  root.addView(button("Usar mi GPS"){gps()})
  val hours=Spinner(this);hours.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,(0..23).map{String.format(Locale.US,"%02d:00",it)});hours.setSelection(hour)
  hours.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{
   override fun onNothingSelected(p:AdapterView<*>?){}
   override fun onItemSelected(p:AdapterView<*>?,v:View?,i:Int,id:Long){hour=i;if(::results.isInitialized)render()}
  };root.addView(hours)
  val days=Spinner(this);days.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Lunes","Martes","Miércoles","Jueves","Viernes","Sábado","Domingo"));days.setSelection(day-1)
  days.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{override fun onNothingSelected(p:AdapterView<*>?){};override fun onItemSelected(p:AdapterView<*>?,v:View?,i:Int,id:Long){day=i+1;if(::results.isInitialized)render()}};root.addView(days)
  val providers=Spinner(this);providers.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Uber + Lyft","Uber","Lyft"))
  providers.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{override fun onNothingSelected(p:AdapterView<*>?){};override fun onItemSelected(p:AdapterView<*>?,v:View?,i:Int,id:Long){provider=listOf("all","uber","lyft")[i];if(::results.isInitialized)render()}};root.addView(providers)
  val filter=CheckBox(this).apply{text="Solo West Side (opcional)";setTextColor(Color.WHITE);setOnCheckedChangeListener{_,b->west=b;render()}};root.addView(filter)
  map=RadarMap();root.addView(map,LinearLayout.LayoutParams(-1,560))
  root.addView(label("Mapa esquemático · color = recomendación relativa, no demanda real",13f))
  query=EditText(this).apply{hint="¿Dónde me conviene moverme?";setTextColor(Color.WHITE);setHintTextColor(Color.LTGRAY);setSingleLine()};root.addView(query)
  root.addView(button("Preguntar al copiloto por voz"){try{startActivityForResult(voice.recognitionIntent(),7)}catch(e:Exception){response.text="Reconocimiento no disponible. Escribe tu pregunta."}})
  root.addView(button("Enviar pregunta"){ask(query.text.toString())})
  root.addView(button("Activar IA local (opcional)"){scope.launch{response.text="Comprobando Gemini Nano…";response.text=if(voice.prepareLocalModel())"IA local disponible" else "IA no disponible; modo básico activo"}})
  response=label("Usa el copiloto estacionado.");root.addView(response)
  root.addView(label("Zonas recomendadas",21f));results=LinearLayout(this).apply{orientation=1};root.addView(results)
  try{data=JSONObject(getSharedPreferences("radar",0).getString("data","{}")?:"{}")}catch(_:Exception){}
  render();scope.launch{refresh()}
 }
 private suspend fun refresh(){
  try{
   val json=withContext(Dispatchers.IO){
    val c=URL("https://raw.githubusercontent.com/railuys-hash/black-nyc-radar/main/data/radar.json").openConnection();c.connectTimeout=12000;c.readTimeout=12000
    JSONObject(c.getInputStream().bufferedReader().use{it.readText()})
   }
   require(json.optJSONObject("counts")!=null&&json.optString("months").isNotBlank())
   data=json;getSharedPreferences("radar",0).edit().putString("data",data.toString()).apply()
  }catch(_:Exception){}
  render()
 }
 private fun counts():Map<Int,Double>{
  val obj=data.optJSONObject("counts")?.optJSONObject(provider)?.optJSONObject("$day-$hour")?:return emptyMap()
  return obj.keys().asSequence().mapNotNull{k->k.toIntOrNull()?.let{it to obj.optDouble(k,0.0)}}.toMap()
 }
 private fun render(){
  rows=RadarEngine.rank(counts(),hour,day>=6,lat,lon,west)
  status.text=if(counts().isEmpty())"Sin datos TLC cargados para esta hora: solo criterio estimado." else "TLC histórico: "+data.optString("months")+" · recogidas promedio/hora · todas las categorías."
  status.append(if(lat==null)"\nGPS no disponible o sin activar." else "\nGPS activo; distancia en línea recta.")
  map.invalidate();results.removeAllViews()
  rows.forEachIndexed{i,r->
   val volume=r.trips?.let{String.format(Locale.US,"%.0f recogidas/h históricas",it)}?:"Sin cifra histórica"
   val dist=r.km?.let{String.format(Locale.US," · %.1f km",it)}?:""
   results.addView(label("${i+1}. ${r.zone.name}\n$volume$dist"))
   results.addView(button("Mapa: ${r.zone.point}"){val u=Uri.parse("geo:0,0?q="+Uri.encode(r.zone.point+", Manhattan, New York"));try{startActivity(Intent(Intent.ACTION_VIEW,u))}catch(_:Exception){startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/search/?api=1&query="+Uri.encode(r.zone.point+", Manhattan, New York"))) )}})
  }
 }
 private fun gps(){
  if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED&&checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),9);return}
  try{val lm=getSystemService(LOCATION_SERVICE) as LocationManager
   val p=lm.getProviders(true).mapNotNull{lm.getLastKnownLocation(it)}.maxByOrNull{it.time}
   if(p!=null&&System.currentTimeMillis()-p.time<300000){lat=p.latitude;lon=p.longitude;render()}
   val provider=if(lm.isProviderEnabled(LocationManager.GPS_PROVIDER)&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
   lm.requestSingleUpdate(provider,{loc->lat=loc.latitude;lon=loc.longitude;render()},mainLooper)
  }catch(_:Exception){response.text="GPS no disponible. Activa ubicación."}
 }
 override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==9&&g.any{it==PackageManager.PERMISSION_GRANTED})gps()}
 override fun onActivityResult(r:Int,c:Int,d:Intent?){super.onActivityResult(r,c,d);if(r==7&&c==RESULT_OK){voice.transcript(d)?.let{query.setText(it);ask(it)}}}
 private fun ask(q:String){
  if(q.isBlank()||busy)return;busy=true;response.text="Consultando radar…"
  val summary="Hora elegida $hour:00, día $day, plataforma $provider. "+status.text+"\n"+rows.take(8).joinToString("; "){r->r.zone.name+" cerca de "+r.zone.point+(r.km?.let{", %.1f km".format(it)}?:"")+(r.trips?.let{", %.0f recogidas/h históricas".format(it)}?:"") }+". Son recomendaciones aproximadas, no solicitudes Black confirmadas."
  scope.launch{try{val a=voice.answer(q,summary);response.text=a.text+(if(a.usedLocalAi)"\nIA local" else "\nModo básico");voice.speak(a.text)}finally{busy=false}}
 }
 override fun onDestroy(){scope.cancel();voice.close();super.onDestroy()}
 inner class RadarMap:View(this@MainActivity){
  val paint=Paint(3)
  override fun onDraw(c:Canvas){
   super.onDraw(c);c.drawColor(Color.rgb(22,45,58))
   val minLat=40.70;val maxLat=40.88;val minLon=-74.035;val maxLon=-73.91
   fun x(l:Double)=((l-minLon)/(maxLon-minLon)*width).toFloat()
   fun y(l:Double)=((maxLat-l)/(maxLat-minLat)*height).toFloat()
   val outline=Path();listOf(40.703 to -74.018,40.717 to -74.015,40.753 to -74.010,40.792 to -73.985,40.817 to -73.962,40.856 to -73.938,40.875 to -73.925,40.872 to -73.911,40.844 to -73.930,40.815 to -73.931,40.777 to -73.943,40.738 to -73.973,40.710 to -73.996).forEachIndexed{i,p->if(i==0)outline.moveTo(x(p.second),y(p.first))else outline.lineTo(x(p.second),y(p.first))};outline.close();paint.color=Color.rgb(55,76,77);c.drawPath(outline,paint)
   rows.asReversed().forEach{r->val rank=rows.indexOf(r);paint.color=when{rank<3->Color.rgb(40,220,151);rank<8->Color.rgb(230,180,61);else->Color.rgb(138,157,167)};c.drawCircle(x(r.zone.lon),y(r.zone.lat),14f,paint);paint.color=Color.BLACK;paint.textSize=14f;paint.textAlign=Paint.Align.CENTER;c.drawText((rank+1).toString(),x(r.zone.lon),y(r.zone.lat)+5,paint)}
   val a=lat;val b=lon;if(a!=null&&b!=null){paint.color=Color.CYAN;c.drawCircle(x(b),y(a),9f,paint)}
   paint.color=Color.WHITE;paint.textSize=17f;paint.textAlign=Paint.Align.LEFT;c.drawText("N ↑",12f,25f,paint)
  }
 }
}
