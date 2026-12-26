package com.personal.limitmonitor

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import kotlin.math.roundToInt

const val mint=0xFF42E6BC.toInt()
const val muted=0xFFADBDD3.toInt()
const val white=Color.WHITE
class MainActivity:Activity(){
    var page="Limit Monitor"
    lateinit var body:LinearLayout
    lateinit var scroll:ScrollView
    var draft=Style()
    var loginStarted=false
    var foreground=false
    val density get()=resources.displayMetrics.density
    fun dp(n:Int)=(n*density).roundToInt()
    fun box(color:Int=0xFF162238.toInt(),radius:Int=16)=GradientDrawable().apply{
        setColor(color);cornerRadius=dp(radius).toFloat()
    }
    fun txt(s:String,size:Int=16,color:Int=white,bold:Boolean=false)=TextView(this).apply{
        text=s;textSize=size.toFloat();setTextColor(color);gravity=Gravity.CENTER_VERTICAL
        if(bold)typeface=Typeface.DEFAULT_BOLD
    }
    fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    fun row()=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
    fun add(v:View,h:Int=-2,gap:Int=13){
        body.addView(v,LinearLayout.LayoutParams(-1,h).apply{topMargin=dp(gap)})
    }
    fun card()=column().apply{
        background=box();setPadding(dp(16),dp(4),dp(16),dp(4));add(this)
    }
    fun line(group:LinearLayout,label:String,value:String="›",tap:()->Unit){
        if(group.childCount>0)group.addView(View(this).apply{setBackgroundColor(0x22ffffff)},-1,1)
        val r=row()
        r.minimumHeight=dp(49)
        r.addView(txt(label),LinearLayout.LayoutParams(0,-2,1f))
        r.addView(txt(value,15,muted))
        r.setOnClickListener{tap()}
        group.addView(r)
    }
    fun action(label:String,primary:Boolean=true,tap:()->Unit){
        add(txt(label,17,if(primary)0xff09121d.toInt() else mint,true).apply{
            gravity=Gravity.CENTER;background=box(if(primary)mint else 0xff162238.toInt())
            setOnClickListener{tap()}
        },dp(48))
    }
    fun toast(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
    fun go(to:String){
        if(page=="授权"&&busy.get())PlusProvider.cancel()
        if(to=="外观设置")draft=prefs.style()
        page=to;scroll.scrollTo(0,0);render()
    }
    // API 26–32 use the legacy callback. API 33+ registers OnBackInvokedCallback below.
    @Suppress("OVERRIDE_DEPRECATION")
    @android.annotation.SuppressLint("GestureBackNavigation")
    override fun onBackPressed()=navigateBack()
    private fun navigateBack(){if(page=="Limit Monitor")finish() else go("Limit Monitor")}
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        page=state?.getString("page")?:page
        loginStarted=state?.getBoolean("login")==true
        draft=state?.getString("draft")?.let{parseStyle(it)}?:prefs.style()
        body=column()
        scroll=ScrollView(this).apply{
            setBackgroundColor(0xff090f1c.toInt());addView(body)
            setOnApplyWindowInsetsListener{v,i->
                if(android.os.Build.VERSION.SDK_INT>=30){
                    val bars=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    v.setPadding(bars.left+dp(16),bars.top+dp(10),bars.right+dp(16),bars.bottom+dp(16))
                } else {
                    @Suppress("DEPRECATION")
                    v.setPadding(dp(16),i.systemWindowInsetTop+dp(10),dp(16),i.systemWindowInsetBottom+dp(16))
                }
                i
            }
        }
        setContentView(scroll)
        if(android.os.Build.VERSION.SDK_INT>=33)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0){navigateBack()}
    }
    override fun onSaveInstanceState(out:Bundle){
        out.putString("page",page);out.putString("draft",draft.encode());out.putBoolean("login",loginStarted)
        super.onSaveInstanceState(out)
    }
    private val due=Runnable{
        if(PlusProvider.authorized&&prefs.freq()>0&&prefs.badge()=="到期")sync()
    }
    override fun onResume(){
        super.onResume();foreground=true;changed={render()};render()
        if(page=="重置提醒")io.execute{applicationContext.schedule(false)}
    }
    override fun onPause(){
        foreground=false;changed=null;main.removeCallbacks(due);super.onPause()
    }
    fun change(edit:SharedPreferences.Editor.()->Unit){
        prefs.edit().apply(edit).apply()
        val app=applicationContext
        io.execute{app.schedule();app.redraw()}
        render()
    }
    private fun sync(login:Boolean=false,browser:Boolean=false){
        if(busy.get())return
        if(!login&&(!PlusProvider.authorized||prefs.badge()=="登录")){go("授权");return}
        loginStarted=login
        val app=applicationContext
        io.execute{app.refresh(login,browser)}
    }
    fun web(url:String){
        runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}
            .onFailure{PlusProvider.cancel();toast("未找到浏览器")}
    }
    fun render(){
        if(!foreground)return
        val provider=PlusProvider
        val p=prefs
        val data=p.usage()
        val running=busy.get()
        if(page=="授权"&&loginStarted&&!running&&provider.message=="已读取 Plus 额度"){
            page="Limit Monitor";loginStarted=false
        }
        if(page=="授权")window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        body.removeAllViews()
        val home=page=="Limit Monitor"
        val header=row()
        header.addView(txt(page,27,white,true),LinearLayout.LayoutParams(0,-2,1f))
        header.addView(txt(if(home)"设置" else "返回").apply{
            gravity=Gravity.CENTER;setOnClickListener{go(if(home)"设置" else "Limit Monitor")}
        },dp(62),dp(48))
        add(header,-2,0)
        if(p.badge()=="演示") add(txt("演示数据 · 非实时额度",16,mint))
        val freq=p.freq()
        main.removeCallbacks(due)
        if(home&&freq>0&&provider.authorized&&!running&&p.badge()!="演示"){
            val now=System.currentTimeMillis()
            listOfNotNull(data.h.reset,data.week.reset).filter{it>now}.minOrNull()?.let{main.postDelayed(due,it-now+50)}
        }
        when(page){
            "Limit Monitor"->{
                readout(data.h,false);readout(data.week,true)
                add(txt("上次更新    "+date(data.last),15,muted).apply{gravity=Gravity.CENTER})
                action(if(running)"刷新中…" else "立即刷新"){sync()}
                if(!provider.authorized||p.badge()=="登录")
                    add(txt("尚未授权 · 点击立即刷新，连接 ChatGPT Plus",13,muted).apply{gravity=Gravity.CENTER})
                else if(provider.message.isNotEmpty()&&provider.message!="已读取 Plus 额度")add(txt(provider.message,14,muted))
                add(txt("桌面小组件",15))
                val c=card()
                line(c,"刷新间隔",if(freq==0)"仅手动" else "$freq 分钟"){go("刷新间隔")}
                line(c,"外观设置"){go("外观设置")}
                line(c,"添加桌面组件","4 × 1  ›"){
                    val m=AppWidgetManager.getInstance(this)
                    if(!m.isRequestPinAppWidgetSupported||!m.requestPinAppWidget(ComponentName(this,MeterWidget::class.java),null,null))
                        toast("请从桌面窗口小工具中添加 Limit Monitor")
                }
            }
            "授权"->{
                val c=card()
                c.addView(txt("使用 ChatGPT 登录",19,white,true),-1,dp(52))
                c.addView(txt("非官方应用。沿用 Codex 开源客户端的登录协议，授权页可能显示 Codex，权限可能超出只读额度。会话仅加密保存在本机。仅在官网输入本机申请的代码，请勿分享。",15,muted))
                if(provider.code.isNotEmpty())c.addView(txt(provider.code,29,mint,true).apply{gravity=Gravity.CENTER},-1,dp(65))
                c.addView(txt(provider.message.ifEmpty{"浏览器登录会回到本机。设备码登录需开启对应权限。"},15,muted).apply{setPadding(0,dp(16),0,dp(16))})
                if(provider.code.isNotEmpty())action("打开官方授权页"){web("https://auth.openai.com/codex/device")}
                if(!running){
                    action("在浏览器使用 ChatGPT 登录"){sync(true,true)}
                    action("申请设备码",false){sync(true)}
                }else action("取消授权",false){provider.cancel()}
                val url=provider.browserUrl
                if(url.isNotEmpty()){provider.browserUrl="";web(url)}
            }
            "刷新间隔"->{
                val c=card()
                listOf(0,15,30,60,120).forEach{n->line(c,if(n==0)"仅手动" else "$n 分钟",if(n==freq)"✓" else ""){change{putInt("interval",n)}}}
                line(card(),"仅 Wi-Fi",if(p.wifi())"开" else "关"){change{putBoolean("wifi",!p.wifi())}}
                add(txt("系统可能延迟执行。仅手动模式关闭定时及到期刷新。",14,muted))
            }
            "重置提醒"->resetSettings()
            "外观设置"->appearance()
            else->{
                val c=card()
                line(c,"授权状态",if(p.badge()=="登录")"授权过期" else if(provider.authorized)"已保存授权" else "未授权"){go("授权")}
                listOf("重新授权","刷新间隔","重置提醒","外观设置").forEach{n->line(c,n){go(if(n=="重新授权")"授权" else n)}}
                line(c,"清空额度缓存"){applicationContext.clearMeter(false);toast("已请求清空")}
                line(c,"退出登录"){applicationContext.clearMeter(true);go("Limit Monitor")}
                if(choices.isNotEmpty()){
                    add(txt("Debug 演示 · 仅本地样例"))
                    val demo=card()
                    choices.forEachIndexed{i,t->line(demo,t){change{putInt("sample",i)};go("Limit Monitor")}}
                }
                add(txt("脱敏诊断"))
                if(p.getBoolean("legacyImported",false))add(txt("已导入 1.0 版设置和缓存",14,muted))
                val ids=widgetIds()
                add(txt("Limit Monitor "+BuildConfig.VERSION_NAME+" · "+BuildConfig.BUILD_TYPE+"\n时区  Asia/Shanghai\n桌面实例  "+ids.size+"  "+ids.joinToString{val(x,y)=dim(it);"${x}×${y}dp"}+"\n"+if(provider.authorized)"Plus · 原生模块" else "暂无授权",15,muted))
            }
        }
    }
    fun readout(w:Window,weekly:Boolean){
        val width=resources.displayMetrics.widthPixels-dp(32)
        val d=(width*.3125f).toInt().coerceIn(dp(74),dp(140))
        val c=row()
        c.background=box(0xff162238.toInt(),18)
        c.setPadding(dp(16),dp(16),dp(14),dp(16))
        val b=Bitmap.createBitmap(d,d,Bitmap.Config.ARGB_8888)
        Canvas(b).ring(d/2f,d/2f,d.toFloat(),d*.075f,w,weekly,prefs.style(),d*.225f)
        c.addView(ImageView(this).apply{setImageBitmap(b);contentDescription=w.percent?.let{"剩余 $it%"}?:"未知"},d,d)
        val details=column()
        details.setPadding((d*.195f).toInt(),0,0,0)
        details.addView(txt(if(weekly)"本周剩余" else "5 小时剩余",20,white,true))
        val state=if(prefs.badge()=="演示")Status.OK else w.state(System.currentTimeMillis())
        details.addView(txt(when(state){
            Status.DUE->"重置时间 · 待更新"
            Status.STALE->"重置时间 · 已过期"
            Status.EXPIRED->"请重新授权"
            else->"重置时间"
        },15,if(state==Status.OK||state==Status.UNKNOWN)muted else 0xffffaa43.toInt()).apply{setPadding(0,dp(6),0,dp(6))})
        details.addView(txt(date(w.reset),17).apply{maxLines=1;setAutoSizeTextTypeUniformWithConfiguration(10,17,1,2)},-1,dp(25))
        c.addView(details,LinearLayout.LayoutParams(0,-2,1f))
        add(c)
    }
}
