package com.personal.limitmonitor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable fun Appearance(initial:Style,data:Usage,badge:String,save:(Style)->Unit) {
    var s by remember { mutableStateOf(initial) }
    val img=remember(s,data,badge){face(1216,304,4f,s,data,badge).asImageBitmap()}
    Image(img,"4×1 实时预览",Modifier.fillMaxWidth().aspectRatio(4f))
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
        TextButton({s=Style()}){Text("恢复默认")}
        Button({save(s)}){Text(if(initial==s)"已保存" else "保存到桌面")}
    }
    CardBlock {
        Line("显示百分号",if(s.showPercent)"开" else "关"){s=s.copy(showPercent=!s.showPercent)}
        Line("显示时间",if(s.dates)"开" else "关"){s=s.copy(dates=!s.dates)}
        Line("分隔线",if(s.divider)"开" else "关"){s=s.copy(divider=!s.divider)}
        Range("透明度 %",s.alpha,0..100){s=s.copy(alpha=it)}
        Range("圆角",s.radius,0..32){s=s.copy(radius=it)}
        Range("环宽",s.stroke,2..7){s=s.copy(stroke=it)}
        Range("数字字号",s.number,8..18){s=s.copy(number=it)}
        Range("日期字号",s.time,8..18){s=s.copy(time=it)}
    }
    CardBlock {
        Palette("背景",s.bg){s=s.copy(bg=it)}
        Palette("5 Hours",s.h){s=s.copy(h=it)}
        Palette("Weekly",s.week){s=s.copy(week=it)}
        Palette("偏低",s.orange){s=s.copy(orange=it)}
        Palette("临界",s.red){s=s.copy(red=it)}
    }
}
@Composable fun Range(label:String,value:Int,limit:IntRange,set:(Int)->Unit) {
    Text("$label   $value")
    Slider(value.toFloat(),{set(it.roundToInt())},valueRange=limit.first.toFloat()..limit.last.toFloat())
}
@Composable fun Palette(label:String,value:Int,set:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        listOf(0x0B1730,0x161616,0x42E6BC,0x49BFFF,0xFF9800,0xFF5252,0xAC8AFF).forEach { n->
            Box(Modifier.size(29.dp).clickable {set(n)}.padding(3.dp).background(Color(n or android.graphics.Color.BLACK),CircleShape)
                .border(if(n==value) 2.dp else 0.dp,if(n==value)white else Color.Transparent,CircleShape))
        }
    }
}
