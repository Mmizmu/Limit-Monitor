package com.personal.limitmonitor

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.TimeUnit

val Context.store by preferencesDataStore("meter")
val interval = intPreferencesKey("interval")
val wifi = booleanPreferencesKey("wifi")
val demo = intPreferencesKey("sample")
val until = longPreferencesKey("retry")
val lastClick = longPreferencesKey("click")
val appearance = stringPreferencesKey("appearance")
fun Style.encode() = listOf(bg,alpha,radius,stroke,h,week,orange,red,number,time,
    if(dates) 1 else 0, if(divider) 1 else 0, if(showPercent) 1 else 0).joinToString(",")
fun Preferences.style(): Style {
    val a = get(appearance)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: return Style()
    if(a.size !in 12..13) return Style()
    return Style(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],a[10]==1,a[11]==1,a.getOrNull(12)==1)
}
private fun Preferences.window(k: String) = Window(this[intPreferencesKey(k)],
    this[longPreferencesKey(k+"reset")],this[longPreferencesKey(k+"updated")],
    Status.entries.getOrNull(this[intPreferencesKey(k+"state")] ?: 0) ?: Status.UNKNOWN)
private fun MutablePreferences.save(k: String, w: Window) {
    remove(intPreferencesKey(k)); remove(longPreferencesKey(k+"reset")); remove(longPreferencesKey(k+"updated"))
    w.percent?.let { this[intPreferencesKey(k)] = it }
    w.reset?.let { this[longPreferencesKey(k+"reset")] = it }
    w.updated?.let { this[longPreferencesKey(k+"updated")] = it }
    this[intPreferencesKey(k+"state")] = w.status.ordinal
}
fun Preferences.usage() = samples(this[demo] ?: 0) ?: Usage(window("h"),window("w"))
fun Preferences.badge(): String {
    if(samples(this[demo] ?: 0)!=null) return "演示"
    val u = usage()
    val states = listOf(u.h,u.week).map { it.state(System.currentTimeMillis()) }
    return when {
        Status.EXPIRED in states -> "登录"
        Status.DUE in states -> "到期"
        Status.STALE in states -> "过期"
        else -> ""
    }
}
private const val RESET = "meter-reset"
private const val JOB = "usage"
private val lock = Mutex()
fun Context.schedule(p: Preferences) {
    val wm = WorkManager.getInstance(this)
    val minutes = p[interval] ?: 30
    if(minutes == 0 || !PlusProvider.authorized || p.badge()=="演示" || p.badge()=="登录") {
        wm.cancelUniqueWork(JOB); wm.cancelUniqueWork(RESET)
        return
    }
    val type = if(p[wifi]==true) NetworkType.UNMETERED else NetworkType.CONNECTED
    val work = PeriodicWorkRequestBuilder<Sync>(minutes.toLong(),TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(type).build())
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,1,TimeUnit.MINUTES).build()
    planReset(p)
    wm.enqueueUniquePeriodicWork(JOB,ExistingPeriodicWorkPolicy.UPDATE,work)
}
private fun Context.planReset(p:Preferences) {
    val wm=WorkManager.getInstance(this)
    wm.cancelUniqueWork(RESET)
    if(!PlusProvider.authorized || p[interval]==0 || p.badge() in listOf("演示","登录")) return
    val now=System.currentTimeMillis()
    val u=p.usage()
    val next=listOfNotNull(u.h.reset,u.week.reset).filter { it>now }.minOrNull() ?: return
    val job=OneTimeWorkRequestBuilder<Due>().setInitialDelay(next-now,TimeUnit.MILLISECONDS).build()
    wm.enqueueUniqueWork(RESET,ExistingWorkPolicy.REPLACE,job)
}
class Due(c:Context,params:WorkerParameters):CoroutineWorker(c,params) {
    override suspend fun doWork():Result {
        val c=applicationContext
        val p=c.store.data.first()
        if(p[interval]!=0 && p.badge()=="到期") {
            c.redraw()
            c.enqueueRefresh()
        }
        return Result.success()
    }
}
fun Context.enqueueRefresh() {
    val job=OneTimeWorkRequestBuilder<Sync>().setBackoffCriteria(BackoffPolicy.EXPONENTIAL,1,TimeUnit.MINUTES).build()
    WorkManager.getInstance(this).enqueueUniqueWork("meter-now",ExistingWorkPolicy.KEEP,job)
}
suspend fun Context.refresh(login:Boolean=false,browser:Boolean=false): Boolean {
    if(!lock.tryLock()) return false
    try {
        val p = store.data.first()
        val now = System.currentTimeMillis()
        if(!login && !allowed(p[lastClick],now)) return false
        if((p[until] ?: 0L)>now) { PlusProvider.message.value="请求受限，请稍后再试"; return true }
        store.edit { it[lastClick]=now }
        if(!login && (!PlusProvider.authorized || p.badge() in listOf("演示","登录"))) {
            redraw()
            return false
        }
        val net = getSystemService(android.net.ConnectivityManager::class.java)
        val caps = net.getNetworkCapabilities(net.activeNetwork)
        val result = if(caps==null || (p[wifi]==true && !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI))) Reading.Retry()
            else try { PlusProvider.request(login,browser) } catch (_:java.io.IOException) { Reading.Retry() }
        if(login && result !is Reading.Success) {
            if(caps==null || (p[wifi]==true && !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)))
                PlusProvider.message.value="请检查网络和仅 Wi-Fi 设置"
            if(result is Reading.Retry && result.afterMillis>0) store.edit { it[until]=System.currentTimeMillis()+result.afterMillis }
            return false
        }
        val u = if(result is Reading.Success) result.data else p.usage().failed(result==Reading.Unauthorized)
        store.edit {
            it.remove(demo); it.save("h",u.h); it.save("w",u.week)
            it[until]=if(result is Reading.Retry) System.currentTimeMillis()+result.afterMillis else 0
        }
        if(result==Reading.Unauthorized) WorkManager.getInstance(this).cancelUniqueWork(JOB)
        if(login) schedule(store.data.first()) else planReset(store.data.first())
        redraw()
        return result is Reading.Retry
    } finally { lock.unlock() }
}
suspend fun Context.clearMeter(logout:Boolean=false) {
    lock.lock()
    try {
        if(logout) PlusProvider.logout()
        WorkManager.getInstance(this).cancelUniqueWork(JOB)
        WorkManager.getInstance(this).cancelUniqueWork(RESET)
        WorkManager.getInstance(this).cancelUniqueWork("meter-now")
        store.edit { it.save("h",Window()); it.save("w",Window()); it.remove(demo); it.remove(until); it.remove(lastClick) }
        redraw()
    } finally { lock.unlock() }
}
class Sync(c:Context, params:WorkerParameters): CoroutineWorker(c,params) {
    override suspend fun doWork() = if(applicationContext.refresh() && runAttemptCount<3 &&
        applicationContext.store.data.first()[interval]!=0) Result.retry() else Result.success()
}
