package com.personal.limitmonitor

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.SeekBar

private const val CHANNEL="quota_reset"
private val Context.manager get()=getSystemService(NotificationManager::class.java)
internal fun SharedPreferences.threshold()=getInt("threshold",DEFAULT_THRESHOLD).coerceIn(0,100)
internal fun SharedPreferences.enabled(k:ResetKind)=getBoolean("alert_"+k.pref,true)
internal fun Context.canAlert():Boolean {
    if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false
    return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
}

private fun Context.postAlert(k:ResetKind,w:Window,test:Boolean=false):Boolean {
    if(!canAlert())return false
    val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
    val text=if(test)"这是一条本地测试通知，实际额度未发生变化。" else if(k==ResetKind.WEEK)"已到本周额度重置时间，点按查看最新额度。"
        else "已到 5 小时额度重置时间，上次读取剩余 ${w.percent}%。"
    val notice=Notification.Builder(this,CHANNEL)
        .setSmallIcon(R.drawable.ic_reset).setColor(mint)
        .setContentTitle(if(test)"重置提醒测试" else if(k==ResetKind.WEEK)"每周额度重置提醒" else "5 小时额度重置提醒")
        .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
        .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true)
        .setContentIntent(open).setWhen(w.reset!!).setTimeoutAfter(if(test)60000L else if(k==ResetKind.WEEK)86400000L else 18000000L)
        .build()
    if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false
    manager.notify(if(test)512 else k.notification,notice)
    return true
}

// Called under the sync lock before replacing the last pre-reset observation.
internal fun Context.checkResets(now:Long){
    val p=prefs
    if(!PlusProvider.authorized || p.badge() in listOf("登录","演示"))return
    val u=p.usage()
    for(k in ResetKind.entries){
        val w=k.window(u)
        val key="handled_"+k.pref
        val at=w.reset?:continue
        val last=p.getLong(key,0)
        if(at>now || at<=last)continue
        if(p.enabled(k) && shouldAlert(k,w,p.threshold(),now,last,p.getLong("since_"+k.pref,0))){
            runCatching{postAlert(k,w)}
        }
        // Do not replay old events after permission or threshold changes.
        p.edit().putLong(key,at).apply()
    }
}

internal fun Context.clearAlerts(){
    val edit=prefs.edit()
    for(k in ResetKind.entries){
        manager.cancel(k.notification)
        edit.remove("handled_"+k.pref).putLong("since_"+k.pref,System.currentTimeMillis())
    }
    edit.apply()
}

internal fun MainActivity.resetSettings(){
    val p=prefs
    val ready=canAlert()
    if(!ready){
        add(txt("系统通知未开启。允许通知后，以下提醒才能送达。",15,muted))
        action("开启系统通知"){
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED &&
                (!p.getBoolean("asked",false)||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))){
                p.edit().putBoolean("asked",true).apply()
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),120)
            }else{
                val intent=if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID,CHANNEL)
                else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
            }
        }
    }
    fun toggle(k:ResetKind,title:String){
        val on=p.enabled(k)
        line(card(),title,if(on)"开" else "关"){
            p.edit().putBoolean("alert_"+k.pref,!on).putLong("since_"+k.pref,System.currentTimeMillis()).apply()
            if(on)manager.cancel(k.notification)
            rescheduleAlerts();render()
        }
    }
    toggle(ResetKind.WEEK,"每周额度重置提醒")
    add(txt("每周到达重置时间时提醒，不限制剩余比例。",14,muted))
    toggle(ResetKind.FIVE,"5 小时额度重置提醒")
    if(p.enabled(ResetKind.FIVE)){
        val c=card()
        val label=txt(getString(R.string.threshold_label,p.threshold()),16,mint,true)
        c.addView(label,-1,dp(44))
        val bar=SeekBar(this)
        bar.max=100;bar.progress=p.threshold();bar.contentDescription="剩余额度阈值"
        val save=Runnable{rescheduleAlerts()}
        bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(b:SeekBar,value:Int,user:Boolean){
                if(!user)return
                label.text=getString(R.string.threshold_label,value)
                p.edit().putInt("threshold",value).apply()
                main.removeCallbacks(save);main.postDelayed(save,400)
            }
            override fun onStartTrackingTouch(b:SeekBar){}
            override fun onStopTrackingTouch(b:SeekBar){}
        })
        c.addView(bar,-1,dp(48))
        val bounds=row()
        bounds.addView(txt("0%  仅用尽时",13,muted),android.widget.LinearLayout.LayoutParams(0,-2,1f))
        bounds.addView(txt("100%  每次",13,muted))
        c.addView(bounds,-1,dp(36))
    }
    if(ready)action("发送测试通知",false){
        val ok=runCatching{postAlert(ResetKind.FIVE,Window(reset=System.currentTimeMillis()),true)}.getOrDefault(false)
        toast(if(ok)"测试通知已发送" else "请检查系统通知权限")
    }
    add(txt("按重置前最后一次成功读取的剩余比例判断。设置自动保存。",14,muted))
    add(txt("提醒使用已知的重置时间，不额外联网。系统省电策略可能延迟通知。仅手动模式下，需刷新才能获取下一次重置时间。",14,muted))
}
internal fun Context.prepareAlerts(){
    if(manager.getNotificationChannel(CHANNEL)==null)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,"额度重置提醒",NotificationManager.IMPORTANCE_DEFAULT))
}
private fun Context.rescheduleAlerts(){
    val app=applicationContext
    io.execute{app.schedule(false)}
}
