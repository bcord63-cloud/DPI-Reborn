package com.dpireborn.app.remote

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dpireborn.app.auth.ApiException
import com.dpireborn.app.auth.AuthRepository
import com.dpireborn.app.data.PkgParser
import com.dpireborn.app.util.CrashLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Rascunho do formulário do Owner. */
data class Draft(
    val app: RemoteApp = RemoteApp(id = RemoteApp.newId()),
    val isNew: Boolean = true,
    val coverBytes: ByteArray? = null,      // capa nova escolhida (ainda não enviada)
    val pkgFileName: String = "",
    val analyzed: String = "",              // texto do que foi lido do PKG
)

class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    lateinit var auth: AuthRepository
    private val repo by lazy { RemoteCatalogRepository(auth) }
    private var includeAll = false

    val apps = MutableStateFlow<List<RemoteApp>>(emptyList())
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val draft = MutableStateFlow<Draft?>(null)
    val saving = MutableStateFlow(false)
    val analyzing = MutableStateFlow(false)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val selectedId = MutableStateFlow<String?>(null)

    fun bind(a: AuthRepository, owner: Boolean) {
        auth = a
        if (includeAll != owner || apps.value.isEmpty()) { includeAll = owner; refresh() }
    }

    fun refresh() {
        if (!::auth.isInitialized || !auth.configured || loading.value) return
        loading.value = true
        error.value = null
        viewModelScope.launch {
            try {
                apps.value = withContext(Dispatchers.IO) { repo.list(includeAll) }
                if (includeAll) logs.value = withContext(Dispatchers.IO) { runCatching { repo.logs() }.getOrDefault(emptyList()) }
            } catch (e: ApiException) {
                error.value = e.message
            } catch (e: Exception) {
                CrashLog.log("remote", "falha ao listar", e)
                error.value = "Não foi possível carregar o catálogo."
            } finally {
                loading.value = false
            }
        }
    }

    // ---------- formulário do Owner ----------
    fun newDraft() { draft.value = Draft() }
    fun editDraft(a: RemoteApp) { draft.value = Draft(app = a, isNew = false) }
    fun cancelDraft() { draft.value = null }
    fun update(f: (RemoteApp) -> RemoteApp) { draft.value = draft.value?.let { it.copy(app = f(it.app)) } }

    private fun displayName(uri: Uri): Pair<String, Long> {
        val cr = getApplication<Application>().contentResolver
        return try {
            cr.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = c.getColumnIndex(OpenableColumns.SIZE)
                    (if (n >= 0) c.getString(n) else "") to (if (s >= 0 && !c.isNull(s)) c.getLong(s) else 0L)
                } else "" to 0L
            } ?: ("" to 0L)
        } catch (e: Exception) { "" to 0L }
    }

    /** Lê o PKG escolhido. Só preenche o que foi realmente lido; o resto fica para o Owner digitar. */
    fun analyzePkg(uri: Uri) {
        val ctx = getApplication<Application>()
        analyzing.value = true
        viewModelScope.launch {
            try {
                val (fileName, size) = withContext(Dispatchers.IO) { displayName(uri) }
                if (!fileName.endsWith(".pkg", ignoreCase = true)) {
                    messages.tryEmit("Escolha um arquivo .pkg.")
                    return@launch
                }
                val dir = File(ctx.cacheDir, "owner_icons").apply { mkdirs() }
                val info = withContext(Dispatchers.IO) { PkgParser.parse(ctx, uri, dir, "pick_${System.currentTimeMillis()}.png") }
                val cover = info.iconPath?.let { p -> withContext(Dispatchers.IO) { runCatching { File(p).readBytes() }.getOrNull() } }
                val coverJpeg = cover?.let { withContext(Dispatchers.IO) { toJpeg(it) } }
                val pkgType = when (info.category) {
                    "gp" -> "Atualização"
                    "ac" -> "DLC"
                    "gd", "gde", "bd" -> "Aplicativo"
                    else -> null
                }
                val lines = buildList {
                    add(if (info.recognized) "PKG reconhecido." else "Não consegui ler os metadados deste PKG. Preencha manualmente.")
                    info.title?.let { add("Nome: $it") }
                    info.contentId?.let { add("Content ID: $it") }
                    info.appVersion?.let { add("Versão: $it") }
                    info.category?.let { add("Categoria do PKG: $it") }
                    add(if (coverJpeg != null) "Capa extraída do PKG." else "Sem capa no PKG: escolha uma imagem.")
                }
                update { a ->
                    a.copy(
                        name = info.title?.takeIf { a.name.isBlank() } ?: a.name,
                        contentId = info.contentId ?: a.contentId,
                        version = info.appVersion ?: a.version,
                        sizeBytes = if (size > 0) size else a.sizeBytes,
                        pkgType = pkgType ?: a.pkgType,
                    )
                }
                draft.value = draft.value?.copy(
                    pkgFileName = fileName,
                    analyzed = lines.joinToString("\n"),
                    coverBytes = coverJpeg ?: draft.value?.coverBytes,
                )
            } catch (e: Exception) {
                CrashLog.log("owner", "falha ao analisar PKG", e)
                messages.tryEmit("Não consegui analisar esse arquivo. Preencha os dados manualmente.")
            } finally {
                analyzing.value = false
            }
        }
    }

    fun pickCover(uri: Uri) {
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                val jpeg = bytes?.let { withContext(Dispatchers.IO) { toJpeg(it) } }
                if (jpeg == null) messages.tryEmit("Essa imagem não pôde ser lida.")
                else draft.value = draft.value?.copy(coverBytes = jpeg)
            } catch (e: Exception) {
                CrashLog.log("owner", "falha ao ler capa", e)
                messages.tryEmit("Essa imagem não pôde ser lida.")
            }
        }
    }

    fun removeCover() {
        draft.value = draft.value?.copy(coverBytes = null)
        update { it.copy(coverUrl = "") }
    }

    private fun toJpeg(src: ByteArray): ByteArray? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(src, 0, src.size, opts)
        if (opts.outWidth <= 0) return null
        var sample = 1
        while (opts.outWidth / sample > 1200 || opts.outHeight / sample > 1200) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(src, 0, src.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    /** Valida e salva. publish=true publica; false salva como rascunho (não visível aos usuários). */
    fun save(publish: Boolean, onDone: () -> Unit) {
        val d = draft.value ?: return
        val a = d.app
        val problem = when {
            a.name.isBlank() -> "Informe o nome do aplicativo."
            publish && a.pkgUrl.isBlank() -> "Para publicar, informe o link https do PKG."
            a.pkgUrl.isNotBlank() && !a.pkgUrl.startsWith("https://") -> "O link do PKG precisa começar com https://"
            else -> null
        }
        if (problem != null) { messages.tryEmit(problem); return }
        if (saving.value) return
        saving.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    var cover = a.coverUrl
                    if (d.coverBytes != null) {
                        val old = cover
                        cover = repo.uploadCover(d.coverBytes)
                        if (old.isNotBlank()) repo.deleteCover(old)
                    }
                    repo.save(a.copy(coverUrl = cover, published = publish))
                }
                messages.tryEmit(if (publish) "Publicado! Os usuários já podem ver." else "Rascunho salvo.")
                draft.value = null
                onDone()
                refresh()
            } catch (e: ApiException) {
                messages.tryEmit(e.message ?: "Erro ao salvar.")
            } catch (e: Exception) {
                CrashLog.log("owner", "falha ao salvar", e)
                messages.tryEmit("Não foi possível salvar. Tente de novo.")
            } finally {
                saving.value = false
            }
        }
    }

    fun setPublished(a: RemoteApp, published: Boolean) {
        viewModelScope.launch {
            try {
                if (published && a.pkgUrl.isBlank()) { messages.tryEmit("Sem link de PKG: edite o app antes de publicar."); return@launch }
                withContext(Dispatchers.IO) { repo.save(a.copy(published = published)) }
                messages.tryEmit(if (published) "Republicado." else "Despublicado.")
                refresh()
            } catch (e: ApiException) {
                messages.tryEmit(e.message ?: "Erro.")
            } catch (e: Exception) {
                messages.tryEmit("Não foi possível alterar.")
            }
        }
    }

    fun remove(a: RemoteApp) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repo.delete(a.id)
                    if (a.coverUrl.isNotBlank()) repo.deleteCover(a.coverUrl) // capa associada
                }
                messages.tryEmit("\"${a.name}\" removido.")
                refresh()
            } catch (e: ApiException) {
                messages.tryEmit(e.message ?: "Erro ao remover.")
            } catch (e: Exception) {
                messages.tryEmit("Não foi possível remover.")
            }
        }
    }
}
