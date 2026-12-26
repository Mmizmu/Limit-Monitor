package com.personal.limitmonitor
import org.junit.Assert.*
import org.junit.Test
class ResetTest {
    private val five=ResetKind.FIVE
    private val week=ResetKind.WEEK
    private val w=Window(20,1000,900,Status.OK)
    private fun due(k:ResetKind=five, value:Window=w, limit:Int=20, now:Long=1000,last:Long=0,since:Long=0)=
        shouldAlert(k,value,limit,now,last,since)
    @Test fun inclusive(){assertTrue(due());assertTrue(due(limit=21));assertFalse(due(limit=19))}
    @Test fun extremes(){assertTrue(due(value=w.copy(left=0),limit=0));assertFalse(due(limit=0));assertTrue(due(value=w.copy(left=100),limit=100))}
    @Test fun weeklyIndependent(){assertTrue(due(week,w.copy(left=100),0))}
    @Test fun noMissingPercent(){assertFalse(due(value=w.copy(left=null)));assertFalse(due(value=w.copy(left=101)))}
    @Test fun before(){assertFalse(due(now=999));assertTrue(due(now=1500))}
    @Test fun noReplay(){assertFalse(due(last=1000));assertFalse(due(since=1000));assertTrue(due(last=700))}
    @Test fun failedRefreshKeepsLast(){assertTrue(due(value=w.copy(status=Status.STALE)));assertFalse(due(value=w.copy(status=Status.EXPIRED)))}
    @Test fun invalidSample(){assertFalse(due(value=w.copy(updated=1001)));assertFalse(due(value=w.copy(reset=null)))}
    @Test fun oldEvents(){assertFalse(due(now=18001000));assertFalse(due(week,now=86401000))}
    @Test fun simultaneous(){assertTrue(due(week));assertTrue(due(five));assertFalse(due(five,last=1000))}
}
