package com.personal.limitmonitor

import android.content.Context
import android.security.keystore.*
import java.io.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import java.util.concurrent.TimeUnit
import org.json.JSONObject



private const val alias = "meter-session-v1"
private fun key(): SecretKey {
    val ks=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getKey(alias,null) as? SecretKey)?.let { return it }
    val gen=KeyGenerator.getInstance("AES","AndroidKeyStore")
    gen.init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    return gen.generateKey()
}
private fun seal(bytes:ByteArray):ByteArray {
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.ENCRYPT_MODE,key())
    return c.iv+c.doFinal(bytes)
}
private fun unseal(bytes:ByteArray):ByteArray {
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes,0,12))
    return c.doFinal(bytes,12,bytes.size-12)
}
// Local Kotlin adaptation of Codex 0.179.0 login and passive usage client.
// Apache-2.0. See assets/third_party/Codex-{LICENSE,NOTICE}.txt.
// Local port using the upstream public OAuth client. No independent OAuth registration.
private const val issuer="https://auth.openai.com"
private const val usageEndpoint="https://chatgpt.com/backend-api/wham/usage"
private const val clientId="app_EMoamEEZ73f0CkXaXp7hrann"
private class HttpFailure(val status:Int):IOException()
private class Stopped:IOException()
private fun b64(b:ByteArray)=android.util.Base64.encodeToString(b,11)
private fun random()=b64(ByteArray(32).also{java.security.SecureRandom().nextBytes(it)})
private fun form(vararg pairs:Pair<String,String>)=pairs.joinToString("&"){(k,v)->k+"="+java.net.URLEncoder.encode(v,"UTF-8")}
private fun JSONObject.value(k:String)=(opt(k) as? String)?.takeIf{it.isNotBlank()}
private fun JSONObject.required(k:String)=value(k) ?: throw IOException()
private fun accountId(jwt:String?):String?=runCatching{
    val body=android.util.Base64.decode(jwt!!.split('.')[1],11)
    JSONObject(String(body,Charsets.UTF_8)).getJSONObject("https://api.openai.com/auth").value("chatgpt_account_id")
}.getOrNull()
class MeterApp:android.app.Application(){
    override fun onCreate(){super.onCreate()
        PlusProvider.context=this
        migratePreferences()
        prepareAlerts()
    }
}
object PlusProvider {
    lateinit var context:android.app.Application
    private val vault get()=File(context.noBackupFilesDir,"session.gcm")
    val authorized get()=vault.isFile
    @Volatile var code=""
    @Volatile var browserUrl=""
    @Volatile var message=""
    @Volatile private var stop=false
    @Volatile private var connection:javax.net.ssl.HttpsURLConnection?=null
    @Volatile private var loop:java.net.ServerSocket?=null
    private var deadline=0L
    private fun clock()=android.os.SystemClock.elapsedRealtime()
    private fun checkTime(){
        if(stop)throw Stopped()
        if(clock()>=deadline)throw java.net.SocketTimeoutException()
    }
    fun cancel(){
        stop=true;code="";browserUrl=""
        val c=connection
        val server=loop
        io.execute{runCatching{server?.close()};runCatching{c?.disconnect()}}
    }
    fun logout(){
        if(vault.exists())check(vault.delete())
        KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry(alias)}
        message=""
    }
    private fun persist(s:JSONObject){
        checkTime()
        val bytes=seal(s.toString().toByteArray())
        val tmp=File(context.noBackupFilesDir,"native.tmp")
        FileOutputStream(tmp).use{it.write(bytes);it.fd.sync()}
        check(tmp.renameTo(vault))
    }
    private fun call(url:String,post:String?=null,session:JSONObject?=null):JSONObject{
        checkTime()
        require(if(session==null)url.startsWith("$issuer/") else url==usageEndpoint)
        val c=java.net.URL(url).openConnection() as javax.net.ssl.HttpsURLConnection
        connection=c
        try{
            c.instanceFollowRedirects=false;c.useCaches=false
            c.connectTimeout=10000;c.readTimeout=15000
            c.setRequestProperty("Accept","application/json")
            c.setRequestProperty("User-Agent","LimitMonitor/1.1 Android")
            if(session!=null){
                c.setRequestProperty("Authorization","Bearer "+session.required("access_token"))
                session.value("account_id")?.let{c.setRequestProperty("ChatGPT-Account-Id",it)}
            }
            if(post!=null){
                c.requestMethod="POST";c.doOutput=true;c.setFixedLengthStreamingMode(post.toByteArray().size)
                c.setRequestProperty("Content-Type",if(post.startsWith("{"))"application/json" else "application/x-www-form-urlencoded")
                c.outputStream.use{it.write(post.toByteArray())}
            }
            if(c.responseCode !in 200..299)throw HttpFailure(c.responseCode)
            val out=ByteArrayOutputStream()
            c.inputStream.use{input->
                val buf=ByteArray(8192)
                while(true){
                    checkTime()
                    val n=input.read(buf)
                    if(n<0)break
                    if(out.size()+n>524288)throw IOException()
                    out.write(buf,0,n)
                }
            }
            return JSONObject(out.toString("UTF-8"))
        }finally{connection=null;c.disconnect()}
    }
    private fun tokens(t:JSONObject,old:JSONObject?=null):JSONObject{
        val access=t.required("access_token")
        val refresh=t.value("refresh_token")?:old?.value("refresh_token")?:throw IOException()
        val id=accountId(t.value("id_token"))?:accountId(access)?:old?.value("account_id")
        return JSONObject().put("access_token",access).put("refresh_token",refresh).put("account_id",id)
    }
    // Retain the original UID, Keystore alias and encrypted file across upgrades.
    // Read the old nested Codex format in memory. Only replace after a successful session change.
    private fun loadStoredSession():JSONObject {
        val bytes=unseal(vault.readBytes())
        try {
            val stored=JSONObject(String(bytes,Charsets.UTF_8))
            val current=stored.optJSONObject("tokens") ?: stored
            if(current.value("access_token")==null || current.value("refresh_token")==null)
                throw java.security.GeneralSecurityException()
            return JSONObject().put("access_token",current.required("access_token"))
                .put("refresh_token",current.required("refresh_token"))
                .put("account_id",current.value("account_id") ?: accountId(current.value("id_token")))
        } finally { bytes.fill(0) }
    }
    private fun exchange(auth:String,verifier:String,redirect:String)=tokens(call("$issuer/oauth/token",form(
        "grant_type" to "authorization_code","client_id" to clientId,"code" to auth,
        "code_verifier" to verifier,"redirect_uri" to redirect)))
    private fun device():JSONObject{
        val api="$issuer/api/accounts/deviceauth"
        val init=call("$api/usercode",JSONObject().put("client_id",clientId).toString())
        val request=JSONObject().put("device_auth_id",init.required("device_auth_id"))
        code=init.value("user_code")?:init.required("usercode")
        request.put("user_code",code)
        message="请在官网核对并授权本机的登录请求";notifyUi()
        val interval=init.optLong("interval",5).coerceIn(5,60)
        while(true){
            val until=clock()+interval*1000
            while(clock()<until){checkTime();Thread.sleep(200)}
            val reply=try{call("$api/token",request.toString())}catch(e:HttpFailure){
                if(e.status==403||e.status==404)continue
                throw e
            }
            code="";message="正在读取额度…";notifyUi()
            return exchange(reply.required("authorization_code"),reply.required("code_verifier"),"$issuer/deviceauth/callback")
        }
    }
    private fun browser():JSONObject{
        val server=java.net.ServerSocket(1455,4,java.net.InetAddress.getByName("127.0.0.1"))
        loop=server
        val state=random()
        val verifier=random()
        val redirect="http://127.0.0.1:1455/auth/callback"
        val challenge=b64(java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        var auth:String?=null
        server.use{
            server.soTimeout=1000
            browserUrl="$issuer/oauth/authorize?"+form("response_type" to "code","client_id" to clientId,
                "redirect_uri" to redirect,"state" to state,"scope" to "openid profile email offline_access",
                "code_challenge" to challenge,"code_challenge_method" to "S256",
                "codex_cli_simplified_flow" to "true","id_token_add_organizations" to "true","originator" to "limit_monitor")
            message="请在系统浏览器中授权";notifyUi()
            while(auth==null){
                checkTime()
                val socket=try{server.accept()}catch(_:java.net.SocketTimeoutException){continue}
                socket.use peer@{client->
                    client.soTimeout=1500
                    val line=try{
                        val input=client.getInputStream().buffered()
                        buildString{while(length<16384){val x=input.read();if(x<0||x==13||x==10)break;append(x.toChar())}}
                    }catch(_:IOException){return@peer}
                    if(!line.startsWith("GET /auth/callback?"))return@peer
                    val uri=android.net.Uri.parse(line.substringAfter("GET ").substringBefore(' '))
                    if(uri.getQueryParameters("state")!=listOf(state))return@peer
                    auth=uri.getQueryParameters("code").singleOrNull()?.takeIf{it.isNotBlank()}?:throw Stopped()
                    runCatching{client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n请返回 Limit Monitor 查看结果。").toByteArray())}
                }
            }
        }
        return exchange(auth!!,verifier,redirect)
    }
    fun request(login:Boolean,browser:Boolean):Reading{
        stop=false;deadline=clock()+if(login)600000 else 40000
        message=if(login)"正在连接授权服务…" else "正在刷新…";notifyUi()
        try {
            var session=when{
                !login -> loadStoredSession()
                browser -> browser()
                else -> device()
            }
            val payload=try{call(usageEndpoint,session=session)}catch(e:HttpFailure){
                if(login || e.status!=401)throw e
                val next=call("$issuer/oauth/token",form("client_id" to clientId,
                    "grant_type" to "refresh_token","refresh_token" to session.required("refresh_token")))
                session=tokens(next,session)
                persist(session)
                call(usageEndpoint,session=session)
            }
            val rate=payload.optJSONObject("rate_limit")
            val rows=listOf("primary_window","secondary_window").mapNotNull { k->
                val o=rate?.optJSONObject(k)?:return@mapNotNull null
                val duration=o.optInt("limit_window_seconds")
                
                windowFromSeconds(duration,o.opt("used_percent") as? Number,o.opt("reset_at") as? Number)
            }
            val data=decode(payload.optString("plan_type"),"codex",rows,System.currentTimeMillis())
            if(data==null){message="未匹配 Plus 账号";return Reading.Unauthorized}
            if(!data.complete()){
                message="缺少完整的双窗口数据，保留上次读数";return Reading.Retry()
            }
            checkTime()
            if(login)persist(session)
            message="已读取 Plus 额度"
            return Reading.Success(data)
        }catch(e:Exception){
            val status=(e as? HttpFailure)?.status
            message=when {
                e is java.security.GeneralSecurityException -> "本机授权不可用，请重新登录"
                stop||e is Stopped ->"已取消授权"
                status==401||status==400->"授权未完成或已失效，请重新授权"
                status==403->"请求被拒绝（403），请检查分应用网络设置"
                status==429->"请求频繁，请稍后重试"
                status!=null->"请求失败（$status）"
                e is java.net.BindException->"登录端口已占用，请改用设备码"
                e is java.net.SocketTimeoutException->"等待超时，请重试"
                else->"连接或授权中断，请检查网络后重试"
            }
            return when{
                status==401||status==400||e is java.security.GeneralSecurityException->Reading.Unauthorized
                status==429->Reading.Retry(3600000)
                else->Reading.Retry()
            }
        }finally{code="";browserUrl="";loop=null}
    }
}
