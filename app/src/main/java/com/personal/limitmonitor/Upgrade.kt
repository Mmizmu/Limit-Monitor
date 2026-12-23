package com.personal.limitmonitor

import android.app.job.JobScheduler
import android.content.*
import androidx.datastore.preferences.PreferencesProto
import java.io.File

internal data class PriorSettings(
    val interval:Int, val wifi:Boolean, val style:Style, val usage:Usage, val retry:Long
)

// Read only the v1.0.0 Preferences DataStore schema. The encrypted session is separate.
internal fun readPrior(bytes:ByteArray):PriorSettings {
    require(bytes.size <= 262144)
    val entries=PreferencesProto.PreferenceMap.parseFrom(bytes).preferencesMap
    fun int(k:String)=entries[k]?.takeIf{it.hasInteger()}?.integer
    fun long(k:String)=entries[k]?.takeIf{it.hasLong()}?.long?.takeIf{it>0}
    fun window(k:String)=Window(
        int(k)?.takeIf{it in 0..100},long(k+"reset"),long(k+"updated"),
        Status.entries.getOrNull(int(k+"state")?:0)?:Status.UNKNOWN
    )
    return PriorSettings(
        int("interval")?.takeIf{it in listOf(0,15,30,60,120)}?:30,
        entries["wifi"]?.takeIf{it.hasBoolean()}?.boolean?:false,
        parseStyle(entries["appearance"]?.takeIf{it.hasString()}?.string),
        Usage(window("h"),window("w")),long("retry")?:0
    )
}

internal fun Context.migratePreferences(){
    if(prefs.getBoolean("importedV1",false))return
    val file=File(filesDir,"datastore/meter.preferences_pb")
    val edit=prefs.edit()
    if(file.isFile){
        val prior=runCatching {
            require(file.length() in 0..262144)
            readPrior(file.readBytes())
        }.getOrElse {
            PlusProvider.message="旧版偏好导入未完成，原文件已保留"
            return
        }
        edit.putBoolean("legacyImported",true)
        if(!prefs.contains("interval"))edit.putInt("interval",prior.interval)
        if(!prefs.contains("wifi"))edit.putBoolean("wifi",prior.wifi)
        if(!prefs.contains("appearance"))edit.putString("appearance",prior.style.encode())
        if(!prefs.contains("cache"))edit.putString("cache",prior.usage.json())
        if(!prefs.contains("until"))edit.putLong("until",prior.retry)
    }
    edit.putBoolean("importedV1",true).apply()
}

internal fun Context.finishUpgrade(){
    val scheduler=getSystemService(JobScheduler::class.java)
    scheduler.allPendingJobs.filter {
        it.service.packageName==packageName &&
        it.service.className=="androidx.work.impl.background.systemjob.SystemJobService"
    }.forEach{scheduler.cancel(it.id)}
    schedule(false)
    redraw()
}

// Android replaces the APK without starting the activity. Rebind the existing widgets.
class Upgraded:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action!=Intent.ACTION_MY_PACKAGE_REPLACED)return
        val pending=goAsync()
        io.execute{try{context.applicationContext.finishUpgrade()}finally{pending.finish()}}
    }
}

