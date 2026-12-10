package com.blacknyc.radar
import org.junit.Test
import org.junit.Assert.*
class RadarEngineTest {
 @Test fun coversBothSides(){val r=RadarEngine.rank(emptyMap(),7,false,null,null);assertTrue(r.any{!it.zone.west});assertTrue(r.any{it.zone.west});assertTrue(r.size>=20)}
 @Test fun westOptional(){assertTrue(RadarEngine.rank(emptyMap(),7,false,null,null,true).all{it.zone.west})}
 @Test fun missingNotZero(){assertTrue(RadarEngine.rank(emptyMap(),7,false,null,null).all{it.trips==null})}
 @Test fun countAndGps(){val z=RadarEngine.zones.first{it.name=="Upper West Side"};val r=RadarEngine.rank(z.ids.associateWith{10.0},7,false,z.lat,z.lon).first{it.zone==z};assertEquals(40.0,r.trips!!,0.01);assertEquals(0.0,r.km!!,0.01)}
 @Test fun noDuplicateIds(){val ids=RadarEngine.zones.flatMap{it.ids};assertEquals(ids.size,ids.toSet().size)}
 @Test fun airportModeUsesDestinationCounts(){
  val z=RadarEngine.zones.first{it.name.contains("Hudson Square")}
  val r=RadarEngine.rank(emptyMap(),7,false,null,null,airport=z.ids.associateWith{30.0},strategy=Strategy.AIRPORT)
  assertEquals(z,r.first().zone);assertEquals(z.ids.size*30.0,r.first().airport!!,0.01)
 }
 @Test fun longModeAndNoData(){val z=RadarEngine.zones.first{it.name.contains("Tribeca")}
  val r=RadarEngine.rank(emptyMap(),7,false,null,null,longTrips=z.ids.associateWith{20.0},strategy=Strategy.LONG)
  assertEquals(z,r.first().zone);assertNull(r.first().airport)}
}
