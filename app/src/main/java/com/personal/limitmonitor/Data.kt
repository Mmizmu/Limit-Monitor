package com.personal.limitmonitor

import android.app.job.*
import android.content.*
import android.net.*
import android.os.*
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

val io = Executors.newCachedThreadPool()
val Context.prefs get()=getSharedPreferences("native", Context.MODE_PRIVATE)
fun SharedPreferences.freq()=getInt("interval",30)
fun SharedPreferences.wifi()=getBoolean("wifi",false)
fun SharedPreferences.style()=parseStyle(getString("appearance",null))
fun SharedPreferences.usage():Usage {
    samples(getInt("sample",0))?.let { return it }
    val j = JSONObject(getString("cache","{}")!!)
    fun row(k:String):Window {
        val w=j.optJSONObject(k) ?: return Window()
        return Window(w.optInt("left",-1).takeIf{it in 0..100},w.optLong("reset").takeIf{it>0},
            w.optLong("updated").takeIf{it>0},Status.entries.getOrNull(w.optInt("status"))?:Status.UNKNOWN)
    }
    return Usage(row("h"),row("w"))
}
fun Usage.json():String {
    fun row(w:Window)=JSONObject().put("left",w.left).put("reset",w.reset)
        .put("updated",w.updated).put("status",w.status.ordinal)
    return JSONObject().put("h",row(h)).put("w",row(week)).toString()
}
fun SharedPreferences.badge():String {
    if(samples(getInt("sample",0))!=null)return "演示"
    val u=usage()
    val states=listOf(u.h,u.week).map{it.state(System.currentTimeMillis())}
    return when {
        getBoolean("expired",false) || Status.EXPIRED in states -> "登录"
        Status.DUE in states -> "到期"
        Status.STALE in states -> "过期"
        else -> ""
    }
}
private const val PERIODIC=110

private const val MANUAL=112
private val Context.jobs get()=getSystemService(JobScheduler::class.java)
private fun Context.job(n:Int)=JobInfo.Builder(n,ComponentName(this,MeterJob::class.java))
private fun Context.network()=if(prefs.wifi()) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
fun Context.enqueueRefresh(){
    jobs.schedule(job(MANUAL).setRequiredNetworkType(network()).setMinimumLatency(0).build())
}
fun Context.schedule(replace:Boolean=true)=synchronized(guard){
    val p=prefs
    val active=PlusProvider.authorized && p.badge() !in listOf("登录","演示")
    val automatic=active && p.freq()>0
    if(!automatic)jobs.cancel(PERIODIC)
    else if(replace || jobs.getPendingJob(PERIODIC)==null)
        jobs.schedule(job(PERIODIC).setPersisted(true).setRequiredNetworkType(network())
            .setPeriodic(p.freq()*60000L).build())
    val u=p.usage()
    val now=System.currentTimeMillis()
    val next=ResetKind.entries.mapNotNull{k->
        val w=k.window(u)
        val at=w.reset?:return@mapNotNull null
        if(!active || at<=now || (!automatic && !(p.enabled(k)&&eligible(k,w,p.threshold())&&canAlert())))null
        else k to at
    }.minByOrNull{it.second}
    // One pending reset job serves both windows and the existing network refresh.
    for(k in ResetKind.entries){
        val pending=jobs.getPendingJob(k.job)
        if(next==null || next.first!=k){
            if(pending!=null)jobs.cancel(k.job)
        }else if(pending?.extras?.getLong("at")!=next.second){
            jobs.schedule(job(k.job).setPersisted(true).setMinimumLatency(next.second-now)
                .setExtras(PersistableBundle().apply{putLong("at",next.second)}).build())
        }
    }
}
class MeterJob:JobService(){
    private val active=mutableSetOf<JobParameters>()
    override fun onStartJob(params:JobParameters):Boolean{
        active.add(params)
        io.execute {
            val retry=runCatching {
                if(ResetKind.entries.any{it.job==params.jobId}) {
                    synchronized(guard){checkResets(System.currentTimeMillis())}
                    redraw()
                    if(prefs.freq()>0)enqueueRefresh()
                    false
                }
                else refresh()
            }.getOrDefault(true)
            val key="attempt"+params.jobId
            val attempt=prefs.getInt(key,0)
            val again=retry && canRetry(attempt,prefs.freq())
            prefs.edit().putInt(key,if(again)attempt+1 else 0).apply()
            main.post {
                if(active.remove(params)){
                    jobFinished(params,again)
                    if(ResetKind.entries.any{it.job==params.jobId})io.execute{schedule(false)}
                }
            }
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{active.remove(params);return prefs.freq()>0}
}
val main by lazy { Handler(Looper.getMainLooper()) }
val busy=AtomicBoolean()
@Volatile var changed:(()->Unit)?=null
fun notifyUi(){main.post{changed?.invoke()}}
private val guard=Any()
fun Context.refresh(login:Boolean=false,browser:Boolean=false):Boolean {
    if(!busy.compareAndSet(false,true))return false
    notifyUi()
    try {
        synchronized(guard){
            val now=System.currentTimeMillis()
            val p=prefs
            if(!login && (!PlusProvider.authorized || p.badge() in listOf("登录","演示") ||
                    !allowed(p.getLong("last",0),now)))return false
            if(p.getLong("until",0)>now){PlusProvider.message="请求受限，请稍后再试";return false}
            p.edit().putLong("last",now).apply()
            val cm=getSystemService(ConnectivityManager::class.java)
            val caps=cm.getNetworkCapabilities(cm.activeNetwork)
            val r=if(caps==null || (p.wifi()&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))){
                PlusProvider.message="请检查网络和仅 Wi-Fi 设置";Reading.Retry()
            }else PlusProvider.request(login,browser)
            val edit=p.edit()
            if(r is Reading.Retry && r.afterMillis>0)edit.putLong("until",System.currentTimeMillis()+r.afterMillis)
            if(login && r !is Reading.Success){edit.apply();return false}
            if(login)clearAlerts() else if(r!=Reading.Unauthorized)checkResets(System.currentTimeMillis())
            val u=if(r is Reading.Success)r.data else p.usage().failed(r==Reading.Unauthorized)
            edit.remove("sample").putBoolean("expired",r==Reading.Unauthorized).putString("cache",u.json()).apply()
            schedule(login);redraw()
            return r is Reading.Retry
        }
    }finally{busy.set(false);notifyUi()}
}
fun Context.clearMeter(logout:Boolean){
    PlusProvider.cancel()
    io.execute{
        synchronized(guard){
            if(logout)PlusProvider.logout()
            jobs.cancel(MANUAL)
            clearAlerts()
            val edit=prefs.edit().remove("cache").remove("sample").remove("last")
            if(logout)edit.remove("expired").remove("until")
            edit.apply()
            schedule();redraw();notifyUi()
        }
    }
}
fun Style.encode() = listOf(bg,alpha,radius,stroke,h,week,orange,red,number,time,
    if(dates) 1 else 0, if(divider) 1 else 0, if(showPercent) 1 else 0).joinToString(",")
fun parseStyle(raw:String?): Style {
    val a = raw?.split(",")?.mapNotNull { it.toIntOrNull() } ?: return Style()
    if(a.size !in 12..13) return Style()
    return Style(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],a[10]==1,a[11]==1,a.getOrNull(12)==1)
}
