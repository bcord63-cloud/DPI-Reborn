package com.dpireborn.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dpireborn.app.remote.REMOTE_CATEGORIES
import com.dpireborn.app.remote.REMOTE_TYPES
import com.dpireborn.app.remote.RemoteApp
import com.dpireborn.app.remote.RemoteViewModel
import com.dpireborn.app.ui.theme.DangerRed
import com.dpireborn.app.ui.theme.SuccessGreen
import com.dpireborn.app.ui.theme.TextSecondary
import com.dpireborn.app.ui.theme.WarnAmber

/** Área exclusiva do Owner. O servidor recusa qualquer escrita de quem não for Owner, esta tela é só a interface. */
@Composable
fun OwnerScreen(rvm: RemoteViewModel, username: String) {
    val draft by rvm.draft.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(0) }

    if (draft != null) {
        BackHandler { rvm.cancelDraft() }
        OwnerForm(rvm)
        return
    }
    if (page != 0) BackHandler { page = 0 }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader(
            title = when (page) { 1 -> "Gerenciar catálogo"; 2 -> "Changelogs"; 3 -> "Administração"; else -> "Painel do Owner" },
            subtitle = "Conectado como $username",
        ) {
            val loading by rvm.loading.collectAsStateWithLifecycle()
            IconButton(onClick = { rvm.refresh() }, enabled = !loading) {
                if (loading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.Refresh, contentDescription = "Atualizar", tint = MaterialTheme.colorScheme.primary)
            }
        }
        when (page) {
            1 -> OwnerManage(rvm)
            2 -> OwnerLogs(rvm)
            3 -> OwnerAdminInfo(rvm)
            else -> OwnerDashboard(rvm) { page = it }
        }
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier) {
    SectionCard(modifier = modifier) {
        Text(value.toString(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun OwnerDashboard(rvm: RemoteViewModel, go: (Int) -> Unit) {
    val apps by rvm.apps.collectAsStateWithLifecycle()
    val logs by rvm.logs.collectAsStateWithLifecycle()
    val error by rvm.error.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (error != null) Text(error ?: "", color = DangerRed)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Aplicativos", apps.count { it.category == "Aplicativos" }, Modifier.weight(1f))
            StatCard("Emuladores", apps.count { it.category == "Emuladores" }, Modifier.weight(1f))
            StatCard("Homebrews", apps.count { it.category == "Homebrew" }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Mídia", apps.count { it.category == "Mídia" }, Modifier.weight(1f))
            StatCard("Ferramentas", apps.count { it.category == "Ferramentas" }, Modifier.weight(1f))
            StatCard("Total", apps.size, Modifier.weight(1f))
        }
        Button(onClick = { rvm.newDraft() }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Filled.Add, contentDescription = null); Text("  Adicionar aplicativo", fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = { go(1) }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("Gerenciar catálogo") }
        OutlinedButton(onClick = { go(2) }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("Changelogs") }
        OutlinedButton(onClick = { go(3) }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("Configurações administrativas") }

        Text("Últimos aplicativos", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (apps.isEmpty()) Text("Nenhum aplicativo cadastrado ainda.", color = TextSecondary)
        apps.take(5).forEach { a ->
            SectionCard(modifier = Modifier.clickable { rvm.editDraft(a) }) {
                Text(a.name, fontWeight = FontWeight.SemiBold)
                Text("${a.category} • ${if (a.published) "Publicado" else "Rascunho"}", color = if (a.published) SuccessGreen else WarnAmber, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Últimas alterações", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (logs.isEmpty()) Text("Sem alterações registradas.", color = TextSecondary)
        logs.take(5).forEach { Text("${it.appName} • ${it.action} por ${it.by}", style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun OwnerManage(rvm: RemoteViewModel) {
    val apps by rvm.apps.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<RemoteApp?>(null) }
    if (apps.isEmpty()) {
        EmptyState(icon = Icons.Filled.Add, title = "Catálogo vazio", text = "Adicione o primeiro aplicativo pelo painel.")
        return
    }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        apps.forEach { a ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverImage(a.coverUrl, Modifier.size(56.dp), a.name)
                    Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(a.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.category} • ${a.pkgType} • ${a.version.ifBlank { "sem versão" }}", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Text(if (a.published) "Publicado" else "Não publicado", color = if (a.published) SuccessGreen else WarnAmber, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { rvm.editDraft(a) }) { Icon(Icons.Filled.Edit, contentDescription = "Editar") }
                    IconButton(onClick = { toDelete = a }) { Icon(Icons.Filled.Delete, contentDescription = "Remover", tint = DangerRed) }
                }
                TextButton(onClick = { rvm.setPublished(a, !a.published) }) { Text(if (a.published) "Despublicar" else "Publicar") }
            }
        }
    }
    toDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Remover \"${a.name}\"?") },
            text = { Text("O item some do catálogo e a capa guardada no servidor é apagada. Isso não pode ser desfeito. Para só esconder dos usuários, use Despublicar.") },
            confirmButton = { TextButton(onClick = { rvm.remove(a); toDelete = null }) { Text("Remover", color = DangerRed) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun OwnerLogs(rvm: RemoteViewModel) {
    val logs by rvm.logs.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (logs.isEmpty()) Text("Sem alterações registradas.", color = TextSecondary)
        logs.forEach {
            SectionCard {
                Text(it.appName, fontWeight = FontWeight.SemiBold)
                Text("${it.action} por ${it.by}", style = MaterialTheme.typography.bodySmall)
                Text(it.at.take(19).replace('T', ' '), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun OwnerAdminInfo(rvm: RemoteViewModel) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Segurança", fontWeight = FontWeight.Bold)
            Text(
                "Seu papel de Owner é definido no servidor. Nenhuma senha de administrador existe neste app. " +
                    "Para trocar a senha ou o papel, use o painel do Supabase (veja backend/LEIA-ME.md).",
                color = TextSecondary,
            )
        }
        SectionCard {
            Text("Servidor", fontWeight = FontWeight.Bold)
            Text(if (rvm.auth.configured) "Configurado" else "Não configurado", color = if (rvm.auth.configured) SuccessGreen else DangerRed)
        }
    }
}

@Composable
private fun ChoiceRow(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Text(label, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { o -> FilterChip(selected = selected == o, onClick = { onSelect(o) }, label = { Text(o) }, colors = chipColors()) }
    }
}

@Composable
private fun OwnerForm(rvm: RemoteViewModel) {
    val d by rvm.draft.collectAsStateWithLifecycle()
    val draft = d ?: return
    val a = draft.app
    val saving by rvm.saving.collectAsStateWithLifecycle()
    val analyzing by rvm.analyzing.collectAsStateWithLifecycle()
    val pkgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) rvm.analyzePkg(uri) }
    val imgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) rvm.pickCover(uri) }
    var confirmCancel by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (draft.isNew) "Novo aplicativo" else "Editar aplicativo", fontSize = 22.sp, fontWeight = FontWeight.Bold)

        SectionCard {
            Text("Arquivo PKG", fontWeight = FontWeight.Bold)
            Text(draft.pkgFileName.ifBlank { "Nenhum arquivo escolhido" }, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { try { pkgPicker.launch(arrayOf("*/*")) } catch (e: Exception) { rvm.messages.tryEmit("Não abriu o seletor de arquivos.") } },
                enabled = !analyzing, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
            ) {
                if (analyzing) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = androidx.compose.ui.graphics.Color.White)
                else Text("Escolher .pkg e analisar")
            }
            if (draft.analyzed.isNotBlank()) Text(draft.analyzed, style = MaterialTheme.typography.bodySmall)
            Text("O app só lê dados reais do arquivo. O que ele não achar, você preenche abaixo.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }

        SectionCard {
            Text("Capa", fontWeight = FontWeight.Bold)
            when {
                draft.coverBytes != null -> {
                    val bmp = remember(draft.coverBytes) { android.graphics.BitmapFactory.decodeByteArray(draft.coverBytes, 0, draft.coverBytes.size)?.asImageBitmap() }
                    if (bmp != null) androidx.compose.foundation.Image(bmp, contentDescription = "Nova capa", modifier = Modifier.fillMaxWidth().height(180.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                }
                a.coverUrl.isNotBlank() -> CoverImage(a.coverUrl, Modifier.fillMaxWidth().height(180.dp), a.name)
                else -> Text("Sem capa", color = TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { try { imgPicker.launch(arrayOf("image/*")) } catch (e: Exception) { rvm.messages.tryEmit("Não abriu o seletor de imagens.") } },
                    modifier = Modifier.weight(1f),
                ) { Text(if (draft.coverBytes != null || a.coverUrl.isNotBlank()) "Trocar capa" else "Escolher imagem") }
                if (draft.coverBytes != null || a.coverUrl.isNotBlank()) {
                    OutlinedButton(onClick = { rvm.removeCover() }, modifier = Modifier.weight(1f)) { Text("Remover") }
                }
            }
        }

        val kt = KeyboardOptions(keyboardType = KeyboardType.Text)
        OutlinedTextField(a.name, { v -> rvm.update { it.copy(name = v) } }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(), keyboardOptions = kt)
        OutlinedTextField(a.description, { v -> rvm.update { it.copy(description = v) } }, label = { Text("Descrição") }, minLines = 3, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        ChoiceRow("Categoria", REMOTE_CATEGORIES, a.category) { c -> rvm.update { it.copy(category = c) } }
        ChoiceRow("Tipo de pacote", REMOTE_TYPES, a.pkgType) { c -> rvm.update { it.copy(pkgType = c) } }
        Text("Plataforma: PS4 (o catálogo é exclusivo PS4)", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(a.version, { v -> rvm.update { it.copy(version = v) } }, label = { Text("Versão") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        OutlinedTextField(a.contentId, { v -> rvm.update { it.copy(contentId = v) } }, label = { Text("Identificador (Content ID)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        OutlinedTextField(
            if (a.sizeBytes > 0) a.sizeBytes.toString() else "", { v -> rvm.update { it.copy(sizeBytes = v.filter(Char::isDigit).take(12).toLongOrNull() ?: 0L) } },
            label = { Text("Tamanho em bytes") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        OutlinedTextField(a.developer, { v -> rvm.update { it.copy(developer = v) } }, label = { Text("Desenvolvedor") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        OutlinedTextField(a.compat, { v -> rvm.update { it.copy(compat = v) } }, label = { Text("Compatibilidade (ex.: firmware)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        OutlinedTextField(a.info, { v -> rvm.update { it.copy(info = v) } }, label = { Text("Informações adicionais") }, minLines = 2, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        OutlinedTextField(
            a.pkgUrl, { v -> rvm.update { it.copy(pkgUrl = v.trim()) } }, label = { Text("Link https do PKG (para o envio ao PS4)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            supportingText = { Text("O PKG não é enviado ao servidor; hospede onde você tem direito de distribuir (ex.: Release do GitHub).") },
        )

        Button(onClick = { rvm.save(true) {} }, enabled = !saving, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
            if (saving) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = androidx.compose.ui.graphics.Color.White)
            else Text("Publicar", fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = { rvm.save(false) {} }, enabled = !saving, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("Salvar rascunho") }
        TextButton(onClick = { confirmCancel = true }, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Descartar alterações?") },
            confirmButton = { TextButton(onClick = { confirmCancel = false; rvm.cancelDraft() }) { Text("Descartar", color = DangerRed) } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Continuar editando") } },
        )
    }
}
