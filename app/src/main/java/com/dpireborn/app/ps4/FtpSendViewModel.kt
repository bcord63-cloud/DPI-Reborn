package com.dpireborn.app.ps4

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dpireborn.app.remote.RemoteApp
import com.dpireborn.app.util.CrashLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class SendState(val label: String) {
    IDLE("Pronto"), WAITING("Aguardando conexão"), CONNECTING("Conectando"), PREPARING("Preparando transferência"),
    SENDING("Transferindo"), CANCELLED("Cancelado"), DONE("Concluído"), ERROR("Erro")
}

data class FtpHistory(val name: String, val host: String, val state: String, val size: Long, val at: Long, val detail: String)

/**
 * Envia um PKG do catálogo ao PS4 por FTP (servidor FTP do GoldHEN). O app baixa do link https e grava no PS4 em
 * streaming, sem guardar cópia no celular. Porta 2121 e pasta /data/pkg são PADRÕES NÃO VERIFICADOS: ficam editáveis.
 */
class FtpSendViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("ftp_cfg", 0)
    private val histFile = File(app.filesDir, "ftp_history.json")

    val state = MutableStateFlow(SendState.IDLE)
    val fileName = MutableStateFlow("")
    val total = MutableStateFlow(0L)
    val sent = MutableStateFlow(0L)
    val error = MutableStateFlow<String?>(null)
    val history = MutableStateFlow(loadHistory())
    val host = MutableStateFlow(prefs.getString("host", "") ?: "")
    val port = MutableStateFlow(prefs.getInt("port", 2121))
    val dir = MutableStateFlow(prefs.getString("dir", "/data/pkg") ?: "/data/pkg")

    private var job: Job? = null
    @Volatile private var ftp: FtpClient? = null
    @Volatile private var http: HttpURLConnection? = null
    @Volatile private var userCancelled = false

    val running: Boolean get() = state.value in setOf(SendState.WAITING, SendState.CONNECTING, SendState.PREPARING, SendState.SENDING)

    fun prefillHost(ip: String?) { if (host.value.isBlank() && !ip.isNullOrBlank()) host.value = ip }

    fun reset() { if (!running) { state.value = SendState.IDLE; error.value = null; sent.value = 0; total.value = 0 } }

    fun start(app: RemoteApp) {
        if (running) return
        val h = host.value.trim()
        val d = dir.value.trim().ifBlank { "/data/pkg" }.let { if (it.startsWith("/")) it else "/$it" }.trimEnd('/')
        val p = port.value
        error.value = null
        if (h.isBlank()) { fail("Informe o IP do PS4 (veja em Configurações de rede do PS4)."); return }
        if (p !in 1..65535) { fail("Porta inválida."); return }
        if (!app.pkgUrl.startsWith("https://")) { fail("Este item não tem link de PKG válido."); return }
        prefs.edit().putString("host", h).putInt("port", p).putString("dir", d).apply()
        val name = fileNameOf(app)
        fileName.value = name
        sent.value = 0
        total.value = app.sizeBytes
        userCancelled = false
        state.value = SendState.WAITING
        job = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { transfer(app, name, h, p, d) }
                if (state.value == SendState.SENDING || state.value == SendState.PREPARING) state.value = SendState.DONE
                record(name, h, app.sizeBytes.coerceAtLeast(sent.value), "Concluído")
            } catch (e: Exception) {
                if (userCancelled) {
                    state.value = SendState.CANCELLED
                    record(name, h, sent.value, "Cancelado")
                } else {
                    CrashLog.log("ftp", "falha no envio", e)
                    val msg = friendly(e, h, p)
                    state.value = SendState.ERROR
                    error.value = msg
                    record(name, h, sent.value, "Erro: $msg")
                }
            } finally {
                closeQuietly()
            }
        }
    }

    private fun fileNameOf(app: RemoteApp): String {
        val fromUrl = app.pkgUrl.substringBefore('?').substringAfterLast('/').takeIf { it.endsWith(".pkg", true) }
        val base = fromUrl ?: (app.name.ifBlank { "app" } + ".pkg")
        return base.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    private fun transfer(app: RemoteApp, name: String, h: String, p: Int, dir: String) {
        state.value = SendState.CONNECTING
        val c = FtpClient(h, p)
        ftp = c
        c.connect()
        c.login()
        state.value = SendState.PREPARING
        if (!c.dirExists(dir)) {
            if (!c.mkdir(dir)) throw java.io.IOException("A pasta $dir não existe no PS4 e não consegui criá-la.")
        }
        val conn = URL(app.pkgUrl).openConnection() as HttpURLConnection
        http = conn
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.instanceFollowRedirects = true
        val code = conn.responseCode
        if (code !in 200..299) throw java.io.IOException("O link do PKG respondeu HTTP $code.")
        val len = conn.contentLengthLong
        if (len > 0) total.value = len
        val dest = "$dir/$name"
        state.value = SendState.SENDING
        var lastTick = 0L
        conn.inputStream.use { input ->
            c.storStream(dest, input) { n ->
                val now = System.currentTimeMillis()
                if (now - lastTick > 250) { sent.value = n; lastTick = now }
            }
        }
        // Confirma pelo tamanho que o PS4 informa (se ele suportar SIZE).
        val remote = try { c.size(dest) } catch (e: Exception) { null }
        val expected = if (len > 0) len else app.sizeBytes
        if (remote != null && expected > 0 && remote != expected) {
            throw java.io.IOException("O arquivo no PS4 ficou com tamanho diferente do esperado ($remote de $expected bytes).")
        }
        sent.value = if (expected > 0) expected else sent.value
        state.value = SendState.DONE
    }

    private fun friendly(e: Exception, h: String, p: Int): String = when (e) {
        is java.net.SocketTimeoutException -> "Tempo esgotado. Confirme que o PS4 está ligado, na mesma rede, e com o FTP do GoldHEN ativo."
        is java.net.ConnectException -> "Não consegui conectar em $h:$p. Verifique o IP, a porta e se o GoldHEN está ativo."
        is java.net.UnknownHostException -> "Endereço não encontrado. Confira o IP do PS4."
        else -> e.message ?: "Falha na transferência."
    }

    private fun fail(msg: String) { error.value = msg; state.value = SendState.ERROR }

    fun cancel() {
        if (!running) return
        userCancelled = true
        job?.cancel()
        // Fechar de outra thread tira o IO bloqueante do ar.
        Thread { closeQuietly() }.start()
    }

    private fun closeQuietly() {
        try { ftp?.abort() } catch (e: Exception) { /* ignora */ }
        try { http?.disconnect() } catch (e: Exception) { /* ignora */ }
        ftp = null
        http = null
    }

    // ---------- histórico ----------
    private fun loadHistory(): List<FtpHistory> = try {
        if (!histFile.exists()) emptyList() else {
            val a = JSONArray(histFile.readText())
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                FtpHistory(o.optString("name"), o.optString("host"), o.optString("state"), o.optLong("size"), o.optLong("at"), o.optString("detail"))
            }
        }
    } catch (e: Exception) { emptyList() }

    private fun record(name: String, h: String, size: Long, detail: String) {
        val list = (listOf(FtpHistory(name, h, state.value.label, size, System.currentTimeMillis(), detail)) + history.value).take(50)
        history.value = list
        try {
            val a = JSONArray()
            list.forEach { a.put(JSONObject().put("name", it.name).put("host", it.host).put("state", it.state).put("size", it.size).put("at", it.at).put("detail", it.detail)) }
            histFile.writeText(a.toString())
        } catch (e: Exception) { /* ignora */ }
    }

    fun clearHistory() { history.value = emptyList(); histFile.delete() }
}
