package com.dpireborn.app.auth

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Erro de API já com texto amigável em português. */
class ApiException(val code: Int, message: String) : Exception(message)

class BackendConfig(val url: String, val anonKey: String) {
    val ready: Boolean get() = url.startsWith("https://") && anonKey.length > 20

    companion object {
        fun load(ctx: Context): BackendConfig = try {
            val txt = ctx.assets.open("backend.json").bufferedReader().use { it.readText() }
            val j = JSONObject(txt)
            BackendConfig(j.optString("url").trim().trimEnd('/'), j.optString("anonKey").trim())
        } catch (e: Exception) {
            BackendConfig("", "")
        }
    }
}

/** Cliente REST mínimo do Supabase (Auth, PostgREST e Storage) sobre HttpURLConnection. Bloqueante. */
class SupabaseApi(val cfg: BackendConfig) {
    class Resp(val code: Int, val body: String)

    fun call(
        method: String,
        path: String,
        body: String? = null,
        token: String? = null,
        headers: Map<String, String> = emptyMap(),
        raw: ByteArray? = null,
        contentType: String = "application/json",
    ): Resp {
        if (!cfg.ready) throw ApiException(0, "O servidor ainda não foi configurado neste app.")
        val c = URL(cfg.url + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 10000
            c.readTimeout = 20000
            c.setRequestProperty("apikey", cfg.anonKey)
            c.setRequestProperty("Authorization", "Bearer " + (token ?: cfg.anonKey))
            c.setRequestProperty("Accept", "application/json")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            val payload = raw ?: body?.toByteArray(Charsets.UTF_8)
            if (payload != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", contentType)
                c.outputStream.use { it.write(payload) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return Resp(code, text)
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException(-1, "Sem conexão com o servidor. Verifique a internet e tente de novo.")
        } finally {
            c.disconnect()
        }
    }

    fun check(r: Resp, fallback: String): Resp {
        if (r.code in 200..299) return r
        throw ApiException(r.code, friendly(r, fallback))
    }

    private fun friendly(r: Resp, fallback: String): String {
        val j = try { JSONObject(r.body) } catch (e: Exception) { null }
        val raw = (j?.optString("msg").orEmpty() + " " + j?.optString("error_description").orEmpty() + " " +
            j?.optString("message").orEmpty() + " " + j?.optString("error_code").orEmpty()).lowercase()
        return when {
            "invalid login" in raw || "invalid_credentials" in raw -> "Usuário ou senha incorretos."
            "already registered" in raw || "user_already_exists" in raw || "duplicate" in raw -> "Esse nome de usuário já está em uso."
            "weak_password" in raw || "password should" in raw -> "A senha é fraca demais. Use pelo menos 8 caracteres."
            "rate" in raw && "limit" in raw -> "Muitas tentativas. Aguarde um pouco e tente de novo."
            r.code == 401 || r.code == 403 -> "Sem permissão para isso."
            r.code >= 500 -> "O servidor está com problemas. Tente mais tarde."
            else -> fallback
        }
    }
}
