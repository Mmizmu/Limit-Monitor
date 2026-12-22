package com.personal.limitmonitor

import android.appwidget.AppWidgetManager
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

val night=Color(0xFF090F1C)
val panel=Color(0xFF162238)
val mint=Color(0xFF42E6BC)
val muted=Color(0xFFADBDD3)
val white=Color.White

class MainActivity: ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme=darkColorScheme(primary=mint,background=night,surface=panel,onSurface=white)) {
                Surface(Modifier.fillMaxSize(),color=night,contentColor=white) { Meter() }
            }
        }
    }
}
@Composable fun CardBlock(body:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(16.dp)).padding(horizontal=16.dp),content=body)
}
@Composable fun Line(label:String,value:String="›",tap:()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(onClick=tap),
        verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=15.sp)
        Text(value,color=muted,fontSize=15.sp)
    }
}
@Composable fun Section(s:String) = Text(s,Modifier.padding(start=5.dp,top=4.dp),fontSize=15.sp)
@Composable fun Action(label:String, tap:()->Unit) {
    Button(tap,Modifier.fillMaxWidth().height(48.dp),shape=RoundedCornerShape(15.dp),
        colors=ButtonDefaults.buttonColors(containerColor=mint,contentColor=night)) {
        Text(label,fontSize=17.sp)
    }
}
@Composable fun Readout(w:Window, weekly:Boolean, s:Style, sample:Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(18.dp))) {
        val d = maxWidth*.3125f
        val scale=(maxWidth.value/346f).coerceIn(.72f,1.28f)
        Row(Modifier.fillMaxWidth().padding(horizontal=maxWidth*.05f,vertical=maxWidth*.046f),
            verticalAlignment=Alignment.CenterVertically) {
            Canvas(Modifier.size(d)) {
                val a=size.width
                drawContext.canvas.nativeCanvas.ring(a/2,a/2,a,a*.075f,w,weekly,s,a*.225f)
            }
            Spacer(Modifier.width(d*.195f))
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(if(weekly)"本周剩余" else "5 小时剩余",fontWeight=FontWeight.Bold,fontSize=(20*scale).sp)
                val status=if(sample)Status.OK else w.state(System.currentTimeMillis())
                Text(when(status) {
                    Status.DUE -> "重置时间 · 待更新"
                    Status.STALE -> "重置时间 · 已过期"
                    Status.EXPIRED -> "请重新授权"
                    else -> "重置时间"
                },color=if(status in listOf(Status.OK,Status.UNKNOWN)) muted else Color(0xFFFFAA43),fontSize=(15*scale).sp)
                Text(date(w.reset),fontSize=(16.5f*scale/androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).sp,maxLines=1,softWrap=false)
            }
        }
    }
}
@Composable fun Meter() {
    val c=LocalActivity.current as MainActivity
    val scope=rememberCoroutineScope()
    val prefs by remember { c.store.data }.collectAsState(initial=emptyPreferences())
    var page by rememberSaveable { mutableStateOf("Limit Monitor") }
    var busy by remember { mutableStateOf(false) }
    val code by PlusProvider.code.collectAsState()
    val link by PlusProvider.browserUrl.collectAsState()
    LaunchedEffect(link) {
        if(link.isNotEmpty() && page=="授权") {
            runCatching { c.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(link))) }
                .onFailure { PlusProvider.cancel();Toast.makeText(c,"未找到浏览器",Toast.LENGTH_SHORT).show() }
        }
    }
    val msg by PlusProvider.message.collectAsState()
    val sample=prefs.badge()=="演示"
    val data=prefs.usage()
    val style=prefs.style()
    val freq=prefs[interval]?:30
    fun toast(t:String) = Toast.makeText(c,t,Toast.LENGTH_SHORT).show()
    fun change(edit:(MutablePreferences)->Unit) {
        scope.launch { val p=c.store.edit { edit(it) }; c.schedule(p); c.redraw() }
    }
    fun sync(login:Boolean=false,browser:Boolean=false) {
        if(busy) return
        if(!login && sample) { toast("演示模式，不发起网络请求");return }
        if(!login && (!PlusProvider.authorized || prefs.badge()=="登录")) { page="授权";return }
        busy=true
        scope.launch {
            try { c.refresh(login,browser); if(login && PlusProvider.authorized && PlusProvider.message.value=="已读取 Plus 额度") page="Limit Monitor" }
            finally {busy=false}
        }
    }
    fun back() {
        if(page=="授权" && busy) PlusProvider.cancel()
        page=if(page=="外观设置" || page=="刷新间隔") "设置" else "Limit Monitor"
    }
    BackHandler(page!="Limit Monitor"){back()}
    DisposableEffect(page) {
        val flag=WindowManager.LayoutParams.FLAG_SECURE
        if(page=="授权") c.window.addFlags(flag)
        onDispose { if(page=="授权") c.window.clearFlags(flag) }
    }
    LaunchedEffect(data,sample,freq) {
        if(!sample && PlusProvider.authorized && freq>0) {
            val next=listOfNotNull(data.h.reset,data.week.reset).minOrNull()
            if(next!=null) { delay((next-System.currentTimeMillis()).coerceAtLeast(0));sync() }
        }
    }
    key(page) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(13.dp)) {
            Row(Modifier.fillMaxWidth().padding(start=5.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(page,Modifier.weight(1f),fontSize=27.sp,fontWeight=FontWeight.Bold)
                TextButton({ if(page=="Limit Monitor") page="设置" else back() }) {
                    Text(if(page=="Limit Monitor") "设置" else "返回",color=white,fontSize=16.sp)
                }
            }
            if(sample && page!="授权") Text("演示数据 · 非实时额度",Modifier.background(Color(0xFF8D3C0A),RoundedCornerShape(8.dp)).padding(8.dp),fontWeight=FontWeight.Bold)
            when(page) {
                "Limit Monitor" -> {
                    Readout(data.h,false,style,sample)
                    Readout(data.week,true,style,sample)
                    Text("上次更新    "+date(data.last),Modifier.align(Alignment.CenterHorizontally).padding(top=7.dp),color=muted,fontSize=15.sp)
                    Action(if(busy)"刷新中…" else "立即刷新"){sync()}
                    if(!sample && (!PlusProvider.authorized || prefs.badge()=="登录")) {
                        Text("尚未授权 · 点击立即刷新，连接 ChatGPT Plus",Modifier.align(Alignment.CenterHorizontally),color=muted,fontSize=13.sp)
                    } else if(!sample && msg.isNotEmpty() && msg!="已读取 Plus 额度") Text(msg,color=muted)
                    Section("桌面小组件")
                    CardBlock {
                        Line("刷新间隔",if(freq==0)"仅手动" else "$freq 分钟"){page="刷新间隔"}
                        HorizontalDivider(color=muted.copy(.18f))
                        Line("外观设置"){page="外观设置"}
                        HorizontalDivider(color=muted.copy(.18f))
                        Line("添加桌面组件","4 × 1  ›"){
                            val manager=AppWidgetManager.getInstance(c)
                            if(!manager.isRequestPinAppWidgetSupported || !manager.requestPinAppWidget(android.content.ComponentName(c,MeterWidget::class.java),null,null))
                                toast("请从桌面的窗口小工具中添加 Limit Monitor")
                        }
                    }
                }
                "授权" -> {
                    CardBlock {
                        Text("使用 ChatGPT 登录",Modifier.padding(vertical=16.dp),fontWeight=FontWeight.Bold,fontSize=19.sp)
                        Text("非官方工具。通过 Codex 查询 Plus 额度，授权权限可能超出只读范围。会话加密保存在本机，运行时有临时明文文件。仅在官网输入本机生成的代码，请勿分享。",color=muted)
                        Spacer(Modifier.height(16.dp))
                        if(code.isNotEmpty()) Text(code,Modifier.align(Alignment.CenterHorizontally),fontSize=31.sp,color=mint)
                        Text(msg.ifEmpty { "浏览器登录会回到本机。设备码方式需开启对应权限。" },Modifier.padding(vertical=16.dp))
                    }
                    if(code.isNotEmpty()) Action("打开官方授权页"){
                        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://auth.openai.com/codex/device"))) }
                            .onFailure { toast("请在浏览器访问 auth.openai.com/codex/device") }
                    } else if(!busy) {
                        Action("在浏览器使用 ChatGPT 登录"){sync(true,true)}
                        OutlinedButton({sync(true)},Modifier.fillMaxWidth()){Text("申请设备码")}
                    }
                    if(busy) TextButton({PlusProvider.cancel()}) {Text("取消授权")}
                }
                "刷新间隔" -> {
                    CardBlock {
                        listOf(0,15,30,60,120).forEach { n ->
                            Line(if(n==0)"仅手动" else "$n 分钟",if(freq==n)"✓" else ""){change { it[interval]=n }}
                        }
                    }
                    CardBlock { Line("仅 Wi-Fi",if(prefs[wifi]==true)"开" else "关"){change { it[wifi]=it[wifi]!=true }} }
                    Text("系统可能延迟执行。未登录和演示模式不启动定时请求。",color=muted)
                }
                "外观设置" -> Appearance(style,data,prefs.badge()){s->change{ it[appearance]=s.encode() }}
                else -> {
                    CardBlock {
                        Line("授权状态",if(prefs.badge()=="登录")"授权过期" else if(PlusProvider.authorized)"已保存授权" else "未授权"){page="授权"}
                        Line("重新授权"){page="授权"}
                        Line("刷新间隔"){page="刷新间隔"}
                        Line("外观设置"){page="外观设置"}
                        Line("清空额度缓存"){scope.launch { c.clearMeter(); c.schedule(c.store.data.first()); toast("已清空") }}
                        Line("退出登录"){scope.launch { PlusProvider.cancel(); c.clearMeter(true);page="Limit Monitor" }}
                    }
                    if(choices.isNotEmpty()) {
                        Section("Debug 演示 · 仅本地样例")
                        CardBlock {
                            choices.chunked(4).forEachIndexed { i,group ->
                                Row(Modifier.fillMaxWidth()) {
                                    group.forEachIndexed { j,t ->
                                        val n=i*4+j
                                        TextButton({change { it[demo]=n };page="Limit Monitor"},Modifier.weight(1f),contentPadding=PaddingValues(0.dp)){
                                            Text(t,color=if((prefs[demo]?:0)==n)mint else white,fontSize=13.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Section("脱敏诊断")
                    Text("Limit Monitor  1.0.0   ·   "+BuildConfig.BUILD_TYPE+"\n时区  Asia/Shanghai\n桌面实例  "+c.widgetIds().size+
                        "   "+c.widgetIds().joinToString { val (x,y)=c.dim(it);"${x}×${y}dp" }+
                        "\n"+(if(sample)"演示" else if(PlusProvider.authorized)"Plus · 官方客户端" else "暂无授权"),color=muted)
                }
            }
        }
    }
}
