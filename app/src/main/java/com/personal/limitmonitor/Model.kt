package com.personal.limitmonitor

import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shanghai = ZoneId.of("Asia/Shanghai")
private fun format(short: Boolean) = DateTimeFormatter.ofPattern(
    if (short) "MM/dd HH:mm" else "uuuu/MM/dd HH:mm", Locale.ROOT
).withResolverStyle(java.time.format.ResolverStyle.STRICT)
fun date(ms: Long?, short: Boolean = false) =
    ms?.let { format(short).format(Instant.ofEpochMilli(it).atZone(shanghai)) } ?: "--"
fun parseDate(s: String) = LocalDateTime.parse(s, format(false)).atZone(shanghai).toInstant().toEpochMilli()

enum class Status { UNKNOWN, OK, STALE, EXPIRED, DUE }
data class Window(val left: Int? = null, val reset: Long? = null, val updated: Long? = null,
                  val status: Status = Status.UNKNOWN) {
    val percent get() = left?.takeIf { it in 0..100 }
    fun due(now: Long) = reset != null && reset <= now
    fun state(now: Long) = if (due(now)) Status.DUE else status
}
data class Usage(val h: Window = Window(), val week: Window = Window()) {
    val last get() = listOfNotNull(h.updated, week.updated).maxOrNull()
    fun failed(expired: Boolean) = Usage(mark(h, expired), mark(week, expired))
    private fun mark(w: Window, expired: Boolean) = w.copy(status = when {
        expired -> Status.EXPIRED
        w.updated != null -> Status.STALE
        else -> Status.UNKNOWN
    })
}
data class Style(val bg: Int = 0x0B1730, val alpha: Int = 70, val radius: Int = 20,
    val stroke: Int = 4, val h: Int = 0x42E6BC, val week: Int = 0x49BFFF,
    val orange: Int = 0xFF9800, val red: Int = 0xFF5252, val number: Int = 12,
    val time: Int = 12, val dates: Boolean = true, val divider: Boolean = true, val showPercent: Boolean = false)
fun sweep(p: Int?) = if (p != null && p in 0..100) -360f * p / 100f else 0f
fun tone(p: Int, weekly: Boolean, style: Style) = when {
    p < 10 -> style.red
    p < 30 -> style.orange
    weekly -> style.week
    else -> style.h
}
fun allowed(last: Long?, now: Long) = last == null || now - last >= 5000L || now < last
sealed interface Reading {
    data class Success(val data: Usage): Reading
    data object Unauthorized: Reading
    data class Retry(val afterMillis: Long = 0): Reading
}
interface UsageProvider {
    val authorized: Boolean
    suspend fun fetch(): Reading
}

data class OfficialWindow(val minutes:Int, val used:Int?, val seconds:Long?)
fun decode(plan:String, bucket:String, rows:List<OfficialWindow>, now:Long):Usage? {
    if(plan!="plus" || bucket!="codex") return null
    fun read(size:Int):Window {
        val row=rows.singleOrNull { it.minutes==size } ?: return Window()
        val left=row.used?.takeIf { it in 0..100 }?.let { 100-it }
        val reset=row.seconds?.takeIf { it in 1..9999999999L }?.times(1000)
        return if(left==null && reset==null) Window() else Window(left,reset,now,Status.OK)
    }
    return Usage(read(300),read(10080))
}
fun canRetry(attempt:Int,interval:Int)=attempt<3 && interval>0
fun Usage.complete()=listOf(h,week).all{it.percent!=null && it.reset!=null}
fun windowFromSeconds(seconds:Int,used:Number?,reset:Number?):OfficialWindow? {
    if(seconds!=18000 && seconds!=604800)return null
    if(used==null || used.toDouble() !in 0.0..100.0 || reset==null || reset.toLong() !in 1L..9999999999L)return null
    return OfficialWindow(seconds/60,used.toInt(),reset.toLong())
}
