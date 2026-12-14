package com.dpireborn.app.remote

import com.dpireborn.app.auth.ApiException
import com.dpireborn.app.auth.AuthRepository
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

val REMOTE_CATEGORIES = listOf("Emuladores", "Homebrew", "Mídia", "Ferramentas", "Aplicativos", "Outros")
val REMOTE_TYPES = listOf("Aplicativo", "DLC", "Atualização", "Outro")

data class RemoteApp(
    val id: String,
    val name: String,
    val description: String = "",
    val category: String = "Aplicativos",
    val pkgType: String = "Aplicativo",
    val version: String = "",
    val contentId: String = "",
    val sizeBytes: Long = 0L,
    val developer: String = "",
    val compat: String = "",
    val info: String = "",
    val pkgUrl: String = "",
    val coverUrl: String = "",
    val published: Boolean = false,
    val updatedAt: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("description", description)
        .put("category", category).put("pkg_type", pkgType).put("platform", "PS4")
        .put("version", version.ifBlank { JSONObject.NULL })
        .put("content_id", contentId.ifBlank { JSONObject.NULL })
        .put("size_bytes", if (sizeBytes > 0) sizeBytes else JSONObject.NULL)
        .put("developer", developer.ifBlank { JSONObject.NULL })
        .put("compat", compat.ifBlank { JSONObject.NULL })
        .put("info", info.ifBlank { JSONObject.NULL })
        .put("pkg_url", pkgUrl.ifBlank { JSONObject.NULL })
        .put("cover_url", coverUrl.ifBlank { JSONObject.NULL })
        .put("published", published)

    companion object {
        private fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k, "")
        fun from(o: JSONObject) = RemoteApp(
            id = o.getString("id"), name = o.s("name"), description = o.s("description"),
            category = o.s("category").ifBlank { "Outros" }, pkgType = o.s("pkg_type").ifBlank { "Aplicativo" },
            version = o.s("version"), contentId = o.s("content_id"),
            sizeBytes = if (o.isNull("size_bytes")) 0L else o.optLong("size_bytes"),
            developer = o.s("developer"), compat = o.s("compat"), info = o.s("info"),
            pkgUrl = o.s("pkg_url"), coverUrl = o.s("cover_url"),
            published = o.optBoolean("published"), updatedAt = o.s("updated_at"),
        )
        fun newId(): String = UUID.randomUUID().toString()
    }
}

data class LogEntry(val appName: String, val action: String, val by: String, val at: String)

/** Catálogo dinâmico no servidor. Leitura pública (só publicados); escrita só pelo Owner (regras RLS no banco). */
class RemoteCatalogRepository(private val auth: AuthRepository) {
    private val api get() = auth.api

    fun list(includeUnpublished: Boolean): List<RemoteApp> {
        val filter = if (includeUnpublished) "" else "&published=eq.true"
        val r = api.check(
            api.call("GET", "/rest/v1/catalog_apps?select=*&order=updated_at.desc$filter", token = auth.token()),
            "Não foi possível carregar o catálogo."
        )
        val arr = JSONArray(r.body)
        return (0 until arr.length()).map { RemoteApp.from(arr.getJSONObject(it)) }
    }

    /** Cria ou atualiza (upsert por id). O servidor recusa se quem pede não for Owner. */
    fun save(app: RemoteApp) {
        val t = auth.token() ?: throw ApiException(401, "Entre na sua conta de administrador.")
        api.check(
            api.call(
                "POST", "/rest/v1/catalog_apps?on_conflict=id", app.toJson().toString(), token = t,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
            ),
            "Não foi possível salvar. Confirme que sua conta é de administrador."
        )
    }

    fun delete(id: String) {
        val t = auth.token() ?: throw ApiException(401, "Entre na sua conta de administrador.")
        api.check(api.call("DELETE", "/rest/v1/catalog_apps?id=eq.$id", token = t), "Não foi possível remover.")
    }

    fun logs(limit: Int = 30): List<LogEntry> {
        val r = api.check(
            api.call("GET", "/rest/v1/catalog_log?select=app_name,action,by_username,at&order=at.desc&limit=$limit", token = auth.token()),
            "Não foi possível carregar o histórico."
        )
        val arr = JSONArray(r.body)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            LogEntry(o.optString("app_name"), o.optString("action"), o.optString("by_username"), o.optString("at"))
        }
    }

    /** Envia a capa (JPEG) ao Storage e devolve a URL pública. */
    fun uploadCover(jpeg: ByteArray): String {
        val t = auth.token() ?: throw ApiException(401, "Entre na sua conta de administrador.")
        val name = UUID.randomUUID().toString() + ".jpg"
        api.check(
            api.call("POST", "/storage/v1/object/covers/$name", token = t, raw = jpeg, contentType = "image/jpeg"),
            "Não foi possível enviar a capa."
        )
        return api.cfg.url + "/storage/v1/object/public/covers/" + URLEncoder.encode(name, "UTF-8")
    }

    /** Remove a capa antiga do Storage quando ela é nossa (ignora falhas). */
    fun deleteCover(url: String) {
        val marker = "/storage/v1/object/public/covers/"
        if (!url.startsWith(api.cfg.url) || marker !in url) return
        val t = auth.token() ?: return
        val name = url.substringAfter(marker)
        try { api.call("DELETE", "/storage/v1/object/covers/$name", token = t) } catch (e: Exception) { /* ignora */ }
    }
}
