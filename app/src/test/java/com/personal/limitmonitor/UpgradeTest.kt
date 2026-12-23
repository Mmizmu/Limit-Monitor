package com.personal.limitmonitor

import androidx.datastore.preferences.PreferencesProto
import org.junit.Assert.*
import org.junit.Test

class UpgradeTest {
    private fun fixture(vararg items:Pair<String,Any>):ByteArray{
        val builder=PreferencesProto.PreferenceMap.newBuilder()
        for((k,v) in items){
            val item=PreferencesProto.Value.newBuilder()
            when(v){
                is Int->item.integer=v
                is Long->item.long=v
                is Boolean->item.boolean=v
                is String->item.string=v
            }
            builder.putPreferences(k,item.build())
        }
        return builder.build().toByteArray()
    }
    @Test fun fullImport(){
        val style=Style(alpha=53,number=17,dates=false,showPercent=true)
        val p=readPrior(fixture("interval" to 15,"wifi" to true,"appearance" to style.encode(),
            "h" to 0,"w" to 100,"hreset" to 2200000000000L,"wreset" to 2200600000000L,
            "hupdated" to 2100000000000L,"hstate" to 1,"wstate" to 2,"retry" to 9000L))
        assertEquals(15,p.interval);assertTrue(p.wifi);assertEquals(style,p.style)
        assertEquals(Window(0,2200000000000L,2100000000000L,Status.OK),p.usage.h)
        assertEquals(Window(100,2200600000000L,null,Status.STALE),p.usage.week)
        assertEquals(9000L,p.retry)
    }
    @Test fun manualAndMissing(){
        val p=readPrior(fixture("interval" to 0,"wifi" to false))
        assertEquals(0,p.interval);assertFalse(p.wifi)
        assertEquals(Usage(),p.usage);assertEquals(Style(),p.style)
    }
    @Test fun badTypes(){
        val p=readPrior(fixture("interval" to 3,"wifi" to "1","h" to -2,"w" to 101,"wstate" to 33))
        assertEquals(30,p.interval);assertFalse(p.wifi);assertEquals(Usage(),p.usage)
    }
    @Test fun corrupted(){
        assertTrue(runCatching{readPrior(byteArrayOf(10,33))}.isFailure)
    }
    @Test fun fullIntervals(){
        for(n in listOf(0,15,30,60,120))assertEquals(n,readPrior(fixture("interval" to n)).interval)
    }
}
