package com.blacknyc.radar
import org.junit.Test
import org.junit.Assert.*
class CopilotRulesTest {
 val rows=RadarEngine.rank(emptyMap(),7,false,null,null)
 @Test fun waiting(){assertTrue(CopilotRules.reply("Should I wait?",rows,false,false).contains("10–15"))}
 @Test fun mentionsLimits(){assertTrue(CopilotRules.reply("Best Black SUV",rows,false,false).contains("not live Black demand"))}
 @Test fun spanish(){assertTrue(CopilotRules.reply("Dónde espero",rows,true,false).contains("estimación"))}
 @Test fun named(){assertTrue(CopilotRules.reply("Tribeca",rows,false,true).contains("Tribeca"))}
}
