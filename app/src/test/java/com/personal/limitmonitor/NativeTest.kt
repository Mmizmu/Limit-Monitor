package com.personal.limitmonitor

import org.junit.Assert.*
import org.junit.Test
class NativeTest {
    @Test fun appearanceRoundTrip(){
        val s=Style(alpha=25,stroke=5,divider=false,showPercent=true,dates=false)
        assertEquals(s,parseStyle(s.encode()))
    }
    @Test fun legacySettings(){
        val s=Style(alpha=40)
        assertEquals(s,parseStyle(s.encode().substringBeforeLast(',')))
        assertEquals(Style(),parseStyle(null))
    }
    @Test fun partialReadingIsNeverSavedAsFresh(){
        val row=OfficialWindow(300,25,200)
        assertFalse(Usage().complete())
        assertFalse(decode("plus","codex",listOf(row),1)!!.complete())
        assertFalse(decode("plus","codex",listOf(row,row,OfficialWindow(10080,50,400)),1)!!.complete())
        assertTrue(decode("plus","codex",listOf(row,OfficialWindow(10080,100,400)),1)!!.complete())
    }
    @Test fun malformedWindows(){
        assertNull(windowFromSeconds(18001,2,100L))
        assertNull(windowFromSeconds(18000,107,100L))
        assertNull(windowFromSeconds(18000,-2,100L))
        assertNull(windowFromSeconds(604800,55,0L))
        assertNull(windowFromSeconds(604800,55,1234567890123L))
        assertEquals(OfficialWindow(10080,0,100L),windowFromSeconds(604800,0,100L))
    }
    @Test fun retryBounded(){
        assertTrue(canRetry(2,30))
        assertFalse(canRetry(3,30))
        assertFalse(canRetry(0,0))
    }
}
