package com.personal.limitmonitor

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.Toast
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

fun Context.widgetIds() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this,MeterWidget::class.java))
fun Context.dim(id:Int): Pair<Int,Int> {
    val o = AppWidgetManager.getInstance(this).getAppWidgetOptions(id)
    val landscape = resources.configuration.orientation == 2
    val w = o.getInt(if(landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val h = o.getInt(if(landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return (if(w<50) 280 else w.coerceAtMost(600)) to (if(h<20) 70 else h.coerceAtMost(180))
}
suspend fun Context.redraw() {
    val p = store.data.first()
    val manager = AppWidgetManager.getInstance(this)
    val action = PendingIntent.getBroadcast(this,0,Intent(this,MeterWidget::class.java).setAction("meter.refresh"),PendingIntent.FLAG_IMMUTABLE)
    val home = PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
    for (id in widgetIds()) {
        val (w,reported) = dim(id)
        // MagicOS includes extra vertical host padding in the reported maximum.
        val h = if(android.os.Build.MANUFACTURER.equals("HONOR",true) && reported*4 in w..(w*1.16f).toInt()) w/4 else reported
        val dp = resources.displayMetrics.density.coerceAtMost(4f)
        val v = RemoteViews(packageName,R.layout.widget)
        val u = p.usage()
        v.setImageViewBitmap(R.id.face,face((w*dp).roundToInt(),(h*dp).roundToInt(),dp,p.style(),u,p.badge()))
        v.setOnClickPendingIntent(R.id.refresh,action)
        v.setOnClickPendingIntent(R.id.open,home)
        v.setContentDescription(R.id.face,p.badge()+" 5 Hours "+(u.h.percent?:"--")+"% Weekly "+(u.week.percent?:"--")+"%")
        manager.updateAppWidget(id,v)
    }
}
class MeterWidget: AppWidgetProvider() {
    override fun onReceive(c:Context, i:Intent) {
        super.onReceive(c,i)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if(i.action=="meter.refresh") {
                    if(PlusProvider.authorized) c.enqueueRefresh() else c.redraw()
                    if(!PlusProvider.authorized) withContext(Dispatchers.Main) {
                        Toast.makeText(c,"请打开 Limit Monitor 登录",Toast.LENGTH_SHORT).show()
                    }
                } else c.redraw()
            } finally { pending.finish() }
        }
    }
}
