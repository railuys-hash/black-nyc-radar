package com.blacknyc.radar
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class RadarSmokeTest {
 @Test fun mainScreenAndCopilot(){
  val i=InstrumentationRegistry.getInstrumentation()
  val intent=Intent(i.targetContext,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  val a=i.startActivitySync(intent) as MainActivity
  fun find(v:View,p:(View)->Boolean):View? {if(p(v))return v;if(v is ViewGroup)for(n in 0 until v.childCount)find(v.getChildAt(n),p)?.let{return it};return null}
  i.waitForIdleSync()
  i.runOnMainSync{
   val root=a.window.decorView
   assertNotNull(find(root){it.contentDescription=="Interactive Manhattan street map"})
   assertNotNull(find(root){it is TextView&&it.text.toString().contains("Locate me")})
   val ask=find(root){it is TextView&&it.text.toString().contains("Ask Radar")}
   assertNotNull(ask);ask!!.performClick()
  }
  i.waitForIdleSync()
  i.runOnMainSync{a.finish()}
 }
}
