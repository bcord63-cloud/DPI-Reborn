package com.dpireborn.app.auth

import android.content.Context
import org.json.JSONObject

data class Session(val access: String, val refresh: String, val expiresAt: Long, val userId: String)
data class Profile(val username: String, val role: String) {
    val isOwner: Boolean get() = role == "owner"
}

object UsernameRules {
    private val re = Regex("^[a-z0-9_]{3,20}$")
    fun normalize(s: String) = s.trim().lowercase()
    fun valid(s: String) = re.matches(normalize(s))
    const val DOMAIN = "users.dpireborn.app"
    /** Aceita "usuario" ou um e-mail completo (só no login). */
    fun toEmail(login: String): String {
        val t = login.trim().lowercase()
        return if ('@' in t) t else "$t@$DOMAIN"
    }
}

/** Autenticação via Supabase Auth. O papel (owner/user) vem SEMPRE do servidor e nunca é guardado no aparelho. */
class AuthRepository(ctx: Context) {
    val api = SupabaseApi(BackendConfig.load(ctx))
    private val secure = SecureStore(ctx)
    @Volatile private var session: Session? = null

    val configured: Boolean get() = api.cfg.ready

    private fun parseSession(body: String): Session {
        val j = JSONObject(body)
        val exp = j.optLong("expires_at", 0L).let { if (it > 0) it * 1000 else System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000 }
        val uid = j.optJSONObject("user")?.optString("id").orEmpty()
        return Session(j.getString("access_token"), j.getString("refresh_token"), exp, uid)
    }

    private fun persist(s: Session) {
        session = s
        secure.put("refresh", s.refresh)
    }

    fun usernameAvailable(u: String): Boolean {
        val r = api.check(
            api.call("POST", "/rest/v1/rpc/username_available", JSONObject().put("u", UsernameRules.normalize(u)).toString()),
            "Não deu para verificar o nome agora."
        )
        return r.body.trim() == "true"
    }

    fun signUp(username: String, password: String): Profile {
        val u = UsernameRules.normalize(username)
        val body = JSONObject().put("email", UsernameRules.toEmail(u)).put("password", password)
            .put("data", JSONObject().put("username", u)).toString()
        val r = api.check(api.call("POST", "/auth/v1/signup", body), "Não foi possível criar a conta.")
        val j = JSONObject(r.body)
        if (!j.has("access_token")) {
            // Servidor com confirmação de e-mail ligada: instruir quem administra.
            throw ApiException(422, "Conta criada, mas o servidor exige confirmação de e-mail. Peça ao administrador para desligá-la.")
        }
        persist(parseSession(r.body))
        return profile()
    }

    fun signIn(login: String, password: String): Profile {
        val body = JSONObject().put("email", UsernameRules.toEmail(login)).put("password", password).toString()
        val r = api.check(api.call("POST", "/auth/v1/token?grant_type=password", body), "Não foi possível entrar.")
        persist(parseSession(r.body))
        return profile()
    }

    /** Tenta retomar a sessão guardada. Null = não há sessão válida. */
    fun restore(): Profile? {
        val refresh = secure.get("refresh") ?: return null
        return try {
            val r = api.check(
                api.call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh).toString()),
                "Sessão expirada."
            )
            persist(parseSession(r.body))
            profile()
        } catch (e: ApiException) {
            if (e.code != -1) secure.remove("refresh") // só apaga se o servidor recusou; sem internet mantém
            null
        }
    }

    fun token(): String? {
        val s = session ?: return null
        if (s.expiresAt - System.currentTimeMillis() > 60_000) return s.access
        return try {
            val r = api.check(
                api.call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", s.refresh).toString()),
                "Sessão expirada."
            )
            val n = parseSession(r.body)
            persist(n)
            n.access
        } catch (e: ApiException) {
            null
        }
    }

    fun profile(): Profile {
        val s = session ?: throw ApiException(401, "Você não está conectado.")
        val r = api.check(
            api.call("GET", "/rest/v1/profiles?select=username,role&id=eq.${s.userId}", token = token()),
            "Não foi possível carregar o perfil."
        )
        val arr = org.json.JSONArray(r.body)
        if (arr.length() == 0) throw ApiException(404, "Perfil não encontrado.")
        val o = arr.getJSONObject(0)
        return Profile(o.getString("username"), o.optString("role", "user"))
    }

    fun signOut() {
        val s = session
        session = null
        secure.remove("refresh")
        if (s != null) {
            try { api.call("POST", "/auth/v1/logout", token = s.access) } catch (e: Exception) { /* já saiu localmente */ }
        }
    }
}
