package com.blacknyc.radar
import kotlin.math.*
data class Zone(val name:String,val lat:Double,val lon:Double,val ids:List<Int>,val premium:Int,val west:Boolean,val point:String)
data class Ranked(val zone:Zone,val trips:Double?,val score:Double,val km:Double?,val airport:Double?=null,val longTrips:Double?=null,val seasonal:Double?=null)
enum class Strategy { PREMIUM, AIRPORT, LONG, VOLUME }
object RadarEngine {
 val zones = listOf(
 Zone("Inwood / Washington Heights",40.855,-73.934,listOf(127,128,153,243,244,120),2,true,"Broadway & W 181st St"),
 Zone("Harlem / Hamilton Heights",40.817,-73.949,listOf(41,42,116,152,166),2,true,"Broadway & W 125th St"),
 Zone("East Harlem",40.796,-73.940,listOf(74,75,194),2,false,"Lexington Ave & E 116th St"),
 Zone("Upper West Side",40.785,-73.979,listOf(24,151,238,239),5,true,"West End Ave & W 76th St"),
 Zone("Upper East Side",40.777,-73.958,listOf(236,237,262,263,140,141),5,false,"Madison Ave & E 76th St"),
 Zone("Central Park",40.781,-73.966,listOf(43),1,false,"Central Park West & W 72nd St"),
 Zone("Lincoln Square",40.773,-73.985,listOf(142,143),5,true,"Broadway & W 62nd St"),
 Zone("Clinton / Hell's Kitchen",40.763,-73.989,listOf(48,50),4,true,"9th Ave & W 54th St"),
 Zone("Midtown North / Center",40.760,-73.979,listOf(161,163),5,false,"5th Ave & W 55th St"),
 Zone("Midtown East / Sutton",40.754,-73.968,listOf(162,229,233),5,false,"Park Ave & E 50th St"),
 Zone("Times Square",40.756,-73.986,listOf(230),4,true,"8th Ave & W 47th St"),
 Zone("Hudson Yards / West Chelsea",40.752,-74.001,listOf(246),5,true,"10th Ave & W 33rd St"),
 Zone("Penn / Garment / Midtown South",40.748,-73.991,listOf(186,100,164),4,true,"7th Ave & W 31st St"),
 Zone("Murray Hill / Kips Bay",40.744,-73.977,listOf(170,137),3,false,"Park Ave & E 36th St"),
 Zone("Flatiron / Union Square",40.739,-73.988,listOf(90,234,107),4,false,"Broadway & E 23rd St"),
 Zone("Chelsea / Meatpacking",40.742,-74.000,listOf(68,158),4,true,"9th Ave & W 16th St"),
 Zone("West Village / Greenwich",40.733,-74.002,listOf(249,113,114),4,true,"Hudson St & Christopher St"),
 Zone("East Village / Stuy Town",40.730,-73.980,listOf(4,79,224),3,false,"2nd Ave & E 10th St"),
 Zone("Hudson Square / SoHo",40.725,-74.007,listOf(125,211,144),5,true,"Hudson St & Dominick St"),
 Zone("Lower East Side / Chinatown",40.716,-73.990,listOf(45,148,232),3,false,"Bowery & Grand St"),
 Zone("Tribeca / Battery Park City",40.716,-74.010,listOf(231,13),5,true,"West Broadway & Chambers St"),
 Zone("Financial District / WTC",40.709,-74.012,listOf(12,87,88,209,261),5,false,"Church St & Vesey St"),
 Zone("Roosevelt Island",40.761,-73.950,listOf(202),1,false,"Main St & Tramway Plaza"))
 fun km(a:Double,b:Double,c:Double,d:Double):Double {
  val p=Math.toRadians(c-a); val q=Math.toRadians(d-b)
  val t=sin(p/2).pow(2)+cos(Math.toRadians(a))*cos(Math.toRadians(c))*sin(q/2).pow(2)
  return 6371*2*asin(sqrt(t.coerceIn(0.0,1.0)))
 }
 fun rank(counts:Map<Int,Double>,hour:Int,weekend:Boolean,lat:Double?,lon:Double?,westOnly:Boolean=false,airport:Map<Int,Double> = emptyMap(),longTrips:Map<Int,Double> = emptyMap(),seasonal:Map<Int,Double> = emptyMap(),strategy:Strategy=Strategy.PREMIUM):List<Ranked>{
  val eligible=zones.filter{!westOnly||it.west}
  val volumes=eligible.associateWith{z->if(z.ids.all{counts.containsKey(it)}) z.ids.sumOf{counts[it]?:0.0} else null}
  fun sum(z:Zone,m:Map<Int,Double>):Double?=if(m.isEmpty())null else z.ids.sumOf{m[it]?:0.0}
  val max=volumes.values.filterNotNull().maxOrNull()?.coerceAtLeast(1.0)?:1.0
  val maxA=eligible.mapNotNull{sum(it,airport)}.maxOrNull()?.coerceAtLeast(1.0)?:1.0
  val maxL=eligible.mapNotNull{sum(it,longTrips)}.maxOrNull()?.coerceAtLeast(1.0)?:1.0
  val maxS=eligible.mapNotNull{sum(it,seasonal)}.maxOrNull()?.coerceAtLeast(1.0)?:1.0
  return eligible.map{z->
   val v=volumes[z]; val distance=if(lat!=null&&lon!=null)km(lat,lon,z.lat,z.lon) else null
   val residential=z.name.startsWith("Upper")||z.name.startsWith("Tribeca")
   val business=z.name.contains("Midtown")||z.name.contains("Financial")||z.name.contains("Hudson Yards")
   val time=if(hour in 5..9&&residential)8 else if(!weekend&&hour in 15..19&&business)8 else if(hour>=20&&z.name.contains("Village"))6 else 0
   val a=sum(z,airport);val l=sum(z,longTrips);val s=sum(z,seasonal)
   val volume=(v?:0.0)/max;val ar=(a?:0.0)/maxA;val lr=(l?:0.0)/maxL;val sr=s?.div(maxS)?:volume
   val trend=0.75*volume+0.25*sr
   val score=when(strategy){
    Strategy.PREMIUM->z.premium*8.0+time+25*trend+18*ar+17*lr-(distance?.times(4)?.coerceAtMost(28.0)?:0.0)
    Strategy.AIRPORT->if(a==null)z.premium*8.0+time+25*trend else 85*ar+z.premium*3.0
    Strategy.LONG->if(l==null)z.premium*8.0+time+25*trend else 85*lr+z.premium*3.0
    Strategy.VOLUME->100*volume
   }-(if(strategy==Strategy.PREMIUM||strategy==Strategy.VOLUME)0.0 else distance?.times(3)?.coerceAtMost(20.0)?:0.0)
   Ranked(z,v,score,distance,a,l,s)
  }.sortedByDescending{it.score}
 }
}
