package com.personal.limitmonitor

internal const val DEFAULT_THRESHOLD=20
internal enum class ResetKind(val pref:String,val job:Int,val notification:Int) {
    FIVE("five",111,510), WEEK("week",113,511);
    fun window(u:Usage)=if(this==WEEK)u.week else u.h
}

internal fun eligible(kind:ResetKind,w:Window,threshold:Int):Boolean {
    val reset=w.reset ?: return false
    val updated=w.updated ?: return false
    if(updated>=reset || w.status !in listOf(Status.OK,Status.STALE))return false
    return kind==ResetKind.WEEK || (w.percent?.let{it<=threshold.coerceIn(0,100)}==true)
}

internal fun shouldAlert(kind:ResetKind,w:Window,threshold:Int,now:Long,last:Long,since:Long):Boolean{
    val reset=w.reset ?:return false
    return eligible(kind,w,threshold) && reset>last && reset>since && now>=reset &&
        now-reset < (if(kind==ResetKind.WEEK) 86400000L else 18000000L)
}
