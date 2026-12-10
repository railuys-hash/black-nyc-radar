package com.blacknyc.radar
import java.util.Locale
object CopilotRules {
 fun reply(question:String,rows:List<Ranked>,spanish:Boolean,gps:Boolean):String {
  if(rows.isEmpty())return if(spanish)"No hay zonas disponibles." else "No zones are available."
  val q=question.lowercase(Locale.ROOT)
  val named=rows.filter{r->r.zone.name.lowercase(Locale.ROOT).split(" / ").any{q.contains(it)}}
  val chosen=if(named.size>=2)named.maxByOrNull{it.score}!! else if(named.size==1)named.first() else rows.first()
  val rank=rows.indexOf(chosen)+1
  val wait=q.contains("wait")||q.contains("esper")||q.contains("stay")||q.contains("quedo")
  val alternative=rows.firstOrNull{it.zone!=chosen.zone}
  val a=if(spanish)"$rank. ${chosen.zone.name}, cerca de ${chosen.zone.point}." else "#$rank: ${chosen.zone.name}, near ${chosen.zone.point}."
  val b=if(wait&&alternative!=null){if(spanish)" Si no llega un viaje en 10–15 minutos, considera ${alternative.zone.name}." else " If no trip arrives in 10–15 minutes, consider ${alternative.zone.name}."}else if(named.size>=2){if(spanish)" Es la mejor de las zonas mencionadas según este cálculo." else " It ranks highest among the areas you mentioned."}else ""
  val c=if(spanish)" Es una estimación, no demanda Black en vivo." else " This is an estimate, not live Black demand."
  val d=if(gps)"" else if(spanish)" GPS no disponible." else " GPS is unavailable."
  return a+b+c+d
 }
}
