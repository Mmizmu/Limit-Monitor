package com.personal.limitmonitor

import org.junit.Assert.*
import org.junit.Test
class MeterTest {
    @Test fun sweeps() {
        listOf(0 to 0f,8 to -28.8f,24 to -86.4f,25 to -90f,50 to -180f,91 to -327.6f,93 to -334.8f,100 to -360f)
            .forEach { (p,a)-> assertEquals(a,sweep(p),.001f) }
    }
    @Test fun thresholds(){
        val s=Style()
        for((a,b) in listOf(100 to 100,93 to 91,30 to 29,24 to 8,10 to 9,0 to 0)){
            for((i,p) in listOf(a,b).withIndex()){
                val expected=when { p<=9->0xFF5252; p<=29->0xFF9800; i==0->0x42E6BC; else->0x49BFFF }
                assertEquals(expected,tone(p,i==1,s))
            }
        }
    }
    @Test fun missing(){
        for(p in listOf(null,-1,101)) assertNull(Window(p).percent)
        assertEquals("--",date(null))
        assertEquals(0,Window(0).percent)
    }
    @Test fun year(){
        val t=parseDate("2032/12/31 23:59")+60000
        assertEquals("01/01 00:00",date(t,true))
        assertEquals("2033/01/01 00:00",date(t))
        assertEquals("1970/01/01 08:00",date(0))
    }
    @Test fun offline(){
        val u=Usage(Window(40,500,100,Status.OK))
        assertEquals(40,u.failed(false).h.left)
        assertEquals(Status.STALE,u.failed(false).h.status)
        assertEquals(Status.UNKNOWN,u.failed(false).week.status)
    }
    @Test fun expired(){ assertEquals(Status.EXPIRED,Usage().failed(true).week.status) }
    @Test fun reset(){
        val w=Window(8,200,100,Status.OK)
        assertEquals(Status.DUE,w.state(200))
        assertEquals(8,w.percent)
    }
    @Test fun debounce(){assertFalse(allowed(0,4999)); assertTrue(allowed(0,5000))}

    @Test fun windowsByLength(){
        val rows=listOf(OfficialWindow(10080,9,parseDate("2033/01/02 08:30")/1000),OfficialWindow(300,7,parseDate("2032/12/31 22:01")/1000))
        val u=requireNotNull(decode("plus","codex",rows,1))
        assertEquals(93,u.h.left)
        assertEquals(91,u.week.left)
        assertEquals("2032/12/31 22:01",date(u.h.reset))
        assertEquals("01/02 08:30",date(u.week.reset,true))
        assertNull(decode("pro","codex",rows,1))
        assertNull(decode("plus","spark",rows,1))
    }
    @Test fun partialWindow(){
        val u=requireNotNull(decode("plus","codex",listOf(OfficialWindow(300,null,100),OfficialWindow(60,99,1)),1))
        assertNull(u.h.left)
        assertEquals(100000L,u.h.reset)
        assertEquals(Window(),u.week)
    }
}
