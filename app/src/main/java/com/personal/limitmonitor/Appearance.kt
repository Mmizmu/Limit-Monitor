package com.personal.limitmonitor

import android.graphics.Color
import android.view.View
import android.widget.*

fun MainActivity.appearance(){
    val preview=ImageView(this)
    fun show(){preview.setImageBitmap(face(1216,304,4f,draft,prefs.usage(),prefs.badge()))}
    add(preview,(resources.displayMetrics.widthPixels-dp(32))/4);show()
    val r=row()
    fun option(t:String,click:()->Unit){
        r.addView(txt(t,16,mint).apply{gravity=17;setOnClickListener{click()}},LinearLayout.LayoutParams(0,dp(48),1f))
    }
    option("恢复默认"){draft=Style();render()}
    option(if(prefs.style()==draft)"已保存" else "保存到桌面"){change{putString("appearance",draft.encode())};toast("已保存")}
    add(r)
    val c=card()
    fun toggle(label:String,v:Boolean,set:(Boolean)->Style){
        line(c,label,if(v)"开" else "关"){draft=set(!v);render()}
    }
    toggle("显示百分号",draft.showPercent){draft.copy(showPercent=it)}
    toggle("显示时间",draft.dates){draft.copy(dates=it)}
    toggle("分隔线",draft.divider){draft.copy(divider=it)}
    fun range(label:String,v:Int,limits:IntRange,set:(Int)->Style){
        val t=txt("$label   $v")
        c.addView(t)
        val bar=SeekBar(this)
        bar.min=limits.first;bar.max=limits.last;bar.progress=v
        bar.contentDescription=label
        bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(b:SeekBar,value:Int,user:Boolean){
                if(user){
                    draft=set(value);t.text=getString(R.string.setting_value,label,value);show()
                    (r.getChildAt(1) as TextView).text="保存到桌面"
                }
            }
            override fun onStartTrackingTouch(b:SeekBar){}
            override fun onStopTrackingTouch(b:SeekBar){}
        })
        c.addView(bar,-1,dp(44))
    }
    range("透明度 %",draft.alpha,0..100){draft.copy(alpha=it)}
    range("圆角",draft.radius,0..32){draft.copy(radius=it)}
    range("环宽",draft.stroke,2..7){draft.copy(stroke=it)}
    range("数字字号",draft.number,8..18){draft.copy(number=it)}
    range("日期字号",draft.time,8..18){draft.copy(time=it)}
    val colors=card()
    fun palette(t:String,value:Int,set:(Int)->Style){
        val group=row()
        group.addView(txt(t),LinearLayout.LayoutParams(0,-2,1f))
        listOf(0x0B1730,0x161616,0x42E6BC,0x49BFFF,0xFF9800,0xFF5252,0xAC8AFF).forEach{n->
            val chip=View(this)
            chip.contentDescription=t+" #"+n.toString(16)
            chip.background=box(n or Color.BLACK,15).apply{if(n==value)setStroke(dp(2),white)}
            chip.setOnClickListener{draft=set(n);render()}
            group.addView(chip,LinearLayout.LayoutParams(dp(23),dp(23)).apply{leftMargin=dp(5)})
        }
        colors.addView(group,-1,dp(48))
    }
    palette("背景",draft.bg){draft.copy(bg=it)}
    palette("5 Hours",draft.h){draft.copy(h=it)}
    palette("Weekly",draft.week){draft.copy(week=it)}
    palette("偏低",draft.orange){draft.copy(orange=it)}
    palette("临界",draft.red){draft.copy(red=it)}
}

