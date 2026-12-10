package com.blacknyc.radar
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.os.SystemClock
import android.os.ParcelFileDescriptor
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
@RunWith(AndroidJUnit4::class)
class RadarSmokeTest {
 @Test fun mainScreenLocationAndCopilot(){
  val i=InstrumentationRegistry.getInstrumentation()
  val pkg=i.targetContext.packageName
  fun shell(cmd:String){ParcelFileDescriptor.AutoCloseInputStream(i.uiAutomation.executeShellCommand(cmd)).use{it.readBytes()}}
  shell("pm grant $pkg android.permission.ACCESS_COARSE_LOCATION")
  shell("pm grant $pkg android.permission.ACCESS_FINE_LOCATION")
  val intent=Intent(i.targetContext,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  val a=i.startActivitySync(intent) as MainActivity
  fun find(v:View,p:(View)->Boolean):View? {if(p(v))return v;if(v is ViewGroup)for(n in 0 until v.childCount)find(v.getChildAt(n),p)?.let{return it};return null}
  fun screenText():String {var result="";i.runOnMainSync{val out=mutableListOf<String>();fun walk(v:View){if(v is TextView)out.add(v.text.toString());if(v is ViewGroup)for(n in 0 until v.childCount)walk(v.getChildAt(n))};walk(a.window.decorView);result=out.joinToString("\n")};return result}
  i.waitForIdleSync()
  i.runOnMainSync{
   val root=a.window.decorView
   assertNotNull(find(root){it.contentDescription=="Interactive Manhattan street map"})
   assertNotNull(find(root){it is TextView&&it.text.toString().contains("Locate me")})
   assertNotNull(find(root){it is TextView&&it.text.toString().contains("Ask Radar")})
   assertNotNull(find(root){it is TextView&&it.text.toString().contains("RECOMMENDED POSITION")})
   assertNotNull(find(root){it is TextView&&it.text.toString()=="Hourly"})
   assertNotNull(find(root){it is TextView&&it.text.toString()=="Today"})
   assertNotNull("Sync status must be visible",find(root){it is TextView&&it.text.toString().startsWith("Last successful sync:")})
   val map=find(root){it.contentDescription=="Interactive Manhattan street map"} as org.osmdroid.views.MapView
   assertTrue("TLC area heatmap must render",map.overlays.any{it is org.osmdroid.views.overlay.Polygon})
   assertTrue("Airport and long trip metrics must be bundled",i.targetContext.assets.open("radar.json").bufferedReader().use{org.json.JSONObject(it.readText()).has("airport")})
  }
  val until=SystemClock.elapsedRealtime()+45000
  while(SystemClock.elapsedRealtime()<until&&!screenText().contains("GPS active"))SystemClock.sleep(1000)
  assertTrue("Emulated GPS did not reach the UI: "+screenText(),screenText().contains("GPS active"))
  fun capture(name:String){try{val shot=i.uiAutomation.takeScreenshot();File(i.targetContext.getExternalFilesDir(null),name).outputStream().use{shot.compress(Bitmap.CompressFormat.PNG,100,it)};shot.recycle()}catch(_:Exception){}}
  i.runOnMainSync{
   val root=a.window.decorView
   val map=find(root){it.contentDescription=="Interactive Manhattan street map"} as org.osmdroid.views.MapView
   map.controller.setZoom(12.0)
   val button=find(root){it is TextView&&it.text.toString()=="Best now"}
   assertNotNull("Best now button must exist",button)
   assertTrue("Best now must handle a tap",button!!.performClick())
   val best=find(root){it is TextView&&it.text.toString().startsWith("#1  ")} as? TextView
   assertNotNull("Best now must select the top-ranked area",best)
   val marker=map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>().firstOrNull{it.title==best!!.text.toString().removePrefix("#1  ")}
   assertNotNull("Recommended area must have a map marker",marker)
   assertEquals("Best now must zoom to the recommended area",14.0,map.zoomLevelDouble,0.01)
   assertEquals(marker!!.position.latitude,map.mapCenter.latitude,0.002)
   assertEquals(marker.position.longitude,map.mapCenter.longitude,0.002)
  }
  capture("radar-home.png")
  i.runOnMainSync{find(a.window.decorView){it is TextView&&it.text.toString().contains("Ask Radar")}!!.performClick()}
  i.waitForIdleSync()
  val dialogUntil=SystemClock.elapsedRealtime()+10000
  fun hasVoice():Boolean{val node=i.uiAutomation.rootInActiveWindow?:return false;return node.findAccessibilityNodeInfosByText("Speak your question").isNotEmpty()}
  while(SystemClock.elapsedRealtime()<dialogUntil&&!hasVoice())SystemClock.sleep(500)
  assertTrue("Voice action must be visible",hasVoice())
  capture("radar-voice.png")
  i.runOnMainSync{a.finish()}
 }
}
