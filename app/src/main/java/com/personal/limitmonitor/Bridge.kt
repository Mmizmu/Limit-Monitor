package com.personal.limitmonitor

import android.content.Context
import android.security.keystore.*
import java.io.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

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
class MeterApp:android.app.Application() {
    override fun onCreate() {
        super.onCreate()
        PlusProvider.context=this
        PlusProvider.cleanup()
    }
}

object PlusProvider:UsageProvider {
    lateinit var context:android.app.Application
    private val dir get()=File(context.noBackupFilesDir,"client")
    private val vault get()=File(context.noBackupFilesDir,"session.gcm")
    override val authorized get()=vault.exists()
    val code=MutableStateFlow("")
    val browserUrl=MutableStateFlow("")
    val message=MutableStateFlow("")
    @Volatile private var running:Process?=null
    fun cancel() { running?.destroy(); code.value="" }
    fun cleanup() { if(dir.exists()) dir.deleteRecursively() }
    fun logout() {
        cancel()
        vault.delete()
        File(context.noBackupFilesDir,"pending.gcm").delete()
        cleanup()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null);deleteEntry(alias) }
        message.value=""
    }
    override suspend fun fetch()=request(false)
    suspend fun request(login:Boolean,browser:Boolean=false):Reading = withContext(Dispatchers.IO) {
        val auth=File(dir,"auth.json")
        var keep=!login
        val resolver=Resolver()
        try {
            cleanup()
            check(dir.mkdirs())
            File(dir,"config.toml").writeText("cli_auth_credentials_store = \"file\"\n[analytics]\nenabled = false\n")
            if(!login) auth.writeBytes(unseal(vault.readBytes()))
            val exe=File(context.applicationInfo.nativeLibraryDir,"libmetercli.so")
            val builder=ProcessBuilder(exe.path,"app-server").directory(dir).redirectError(File("/dev/null"))
            prepare(builder,dir,resolver)
            val process=builder.start()
            running=process
            val timer=launch(Dispatchers.IO) { delay(if(login) 600000L else 38000L); process.destroy() }
            try {
                val input=process.inputStream.bufferedReader()
                val output=process.outputStream.bufferedWriter()
                fun send(s:String) { output.write(s+"\n");output.flush() }
                fun receive(id:Int):JSONObject {
                    while(true) {
                        val o=JSONObject(input.readLine() ?: throw IOException())
                        if(id==0 && o.optString("method")=="account/login/completed") return o.getJSONObject("params")
                        if(id!=0 && o.optInt("id")==id) return o
                    }
                }
                send("""{"id":1,"method":"initialize","params":{"clientInfo":{"name":"limit_monitor","version":"1.0.0"}}}""")
                require(receive(1).has("result"))
                send("""{"method":"initialized"}""")
                if(login) {
                    message.value=if(browser)"正在启动官方登录…" else "正在申请设备码…"
                    if(browser) send("""{"id":2,"method":"account/login/start","params":{"type":"chatgpt"}}""")
                    else send("""{"id":2,"method":"account/login/start","params":{"type":"chatgptDeviceCode"}}""")
                    val reply=receive(2)
                    if(!reply.has("result")) {
                        val reason=reply.optJSONObject("error")?.optString("message").orEmpty()
                        message.value=when {
                            "403" in reason -> "官方服务拒绝请求（403）"
                            "429" in reason -> "请求受限，请稍后再试"
                            else -> if(browser)"无法启动本机回调，请使用设备码" else "设备码申请失败，请检查网络或设备码登录权限"
                        }
                        return@withContext Reading.Retry(if("429" in reason) 3600000L else 0L)
                    }
                    val r=reply.getJSONObject("result")
                    if(browser) {
                        val url=r.getString("authUrl")
                        val uri=java.net.URI(url)
                        require(uri.scheme=="https" && uri.host=="auth.openai.com" && uri.userInfo==null && uri.port in listOf(-1,443))
                        browserUrl.value=url
                    } else {
                    require(r.getString("verificationUrl")=="https://auth.openai.com/codex/device")
                    code.value=r.getString("userCode")
                    }
                    message.value="请在官方网页完成授权"
                    val done=receive(0)
                    code.value=""
                    if(!done.optBoolean("success") || done.optString("loginId")!=r.optString("loginId")){
                        message.value="授权未完成，请核对官方错误提示"
                        return@withContext Reading.Unauthorized
                    }
                    // Commit a new session only after matching the subscription and windows.
                    message.value="授权成功，正在读取额度…"
                }
                send("""{"id":3,"method":"account/rateLimits/read"}""")
                val answer=receive(3)
                val limits=answer.optJSONObject("result")?.optJSONObject("rateLimits")
                if(limits==null) {
                    val error=answer.optJSONObject("error")?.optString("message").orEmpty()
                    message.value="未取得额度"
                    return@withContext when {
                        "401" in error || "unauthorized" in error.lowercase() -> Reading.Unauthorized
                        "429" in error -> Reading.Retry(3600000)
                        else -> Reading.Retry()
                    }
                }
                val rows=listOfNotNull(limits.optJSONObject("primary"),limits.optJSONObject("secondary")).map { o ->
                    OfficialWindow(o.optInt("windowDurationMins"),(o.opt("usedPercent") as? Number)?.toInt(),
                        (o.opt("resetsAt") as? Number)?.toLong())
                }
                val data=decode(limits.optString("planType"),limits.optString("limitId"),rows,System.currentTimeMillis())
                if(data==null){
                    message.value="未匹配已核对的 Plus 额度窗口"
                    keep=false
                    return@withContext Reading.Unauthorized
                }
                message.value=if(data.last==null) "缺少两个额度窗口" else "已读取 Plus 额度"
                if(data.last==null) Reading.Retry() else {
                    keep=true
                    Reading.Success(data)
                }
            } finally { timer.cancel();process.destroy();if(!process.waitFor(1,TimeUnit.SECONDS))process.destroyForcibly() }
        } catch(e:Exception) {
            if(e is CancellationException) throw e
            if(e is java.security.GeneralSecurityException) return@withContext Reading.Unauthorized
            message.value="连接或授权中断，请重试"
            Reading.Retry()
        } finally {
            running=null
            browserUrl.value=""
            resolver.close()
            code.value=""
            try {
                if(keep && auth.isFile && auth.length()>0) {
                    val tmp=File(context.noBackupFilesDir,"pending.gcm")
                    tmp.writeBytes(seal(auth.readBytes()))
                    check(tmp.renameTo(vault))
                }
            } finally { cleanup() }
        }
    }
}
fun prepare(b:ProcessBuilder, dir:File, resolver:Resolver) {
    val certs=File(dir,"roots.pem")
    val factory=javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as java.security.KeyStore?)
    certs.bufferedWriter().use { out ->
        factory.trustManagers.filterIsInstance<javax.net.ssl.X509TrustManager>().flatMap { it.acceptedIssuers.asList() }.forEach {
            out.write("-----BEGIN CERTIFICATE-----\n")
            out.write(android.util.Base64.encodeToString(it.encoded,android.util.Base64.DEFAULT))
            out.write("-----END CERTIFICATE-----\n")
        }
    }
    b.environment().putAll(mapOf("HOME" to dir.path,"CODEX_HOME" to dir.path,"TMPDIR" to dir.path,
        "XDG_CONFIG_HOME" to dir.path, "HTTPS_PROXY" to resolver.url, "SSL_CERT_FILE" to certs.path,
        "CODEX_CA_CERTIFICATE" to certs.path, "RUST_LOG" to "off"))
}
