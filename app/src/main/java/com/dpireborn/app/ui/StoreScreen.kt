package com.dpireborn.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.dpireborn.app.AppViewModel
import com.dpireborn.app.ps4.FtpSendViewModel
import com.dpireborn.app.ps4.SendState
import com.dpireborn.app.remote.REMOTE_CATEGORIES
import com.dpireborn.app.remote.RemoteApp
import com.dpireborn.app.remote.RemoteViewModel
import com.dpireborn.app.ui.theme.DangerRed
import com.dpireborn.app.ui.theme.OutlineDim
import com.dpireborn.app.ui.theme.SuccessGreen
import com.dpireborn.app.ui.theme.SurfaceHigh
import com.dpireborn.app.ui.theme.TextSecondary

@Composable
fun CoverImage(url: String, modifier: Modifier, name: String) {
    if (url.isNotBlank()) {
        AsyncImage(model = url, contentDescription = name, contentScale = ContentScale.Crop, modifier = modifier.clip(RoundedCornerShape(14.dp)))
    } else {
        Box(modifier = modifier.clip(RoundedCornerShape(14.dp)).background(SurfaceHigh), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase().ifBlank { "?" }, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun StorePanel(rvm: RemoteViewModel, fvm: FtpSendViewModel, vm: AppViewModel, configured: Boolean) {
    val apps by rvm.apps.collectAsStateWithLifecycle()
    val loading by rvm.loading.collectAsStateWithLifecycle()
    val error by rvm.error.collectAsStateWithLifecycle()
    val selectedId by rvm.selectedId.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("Todos") }
    val sel = apps.firstOrNull { it.id == selectedId }

    if (sel != null) {
        BackHandler { rvm.selectedId.value = null }
        StoreDetail(sel, fvm, vm) { rvm.selectedId.value = null }
        return
    }
    val shown = apps.filter { it.published }
        .filter { cat == "Todos" || it.category == cat }
        .filter { query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true) }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Buscar na loja") }, leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
        )
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            items(listOf("Todos") + REMOTE_CATEGORIES) { c ->
                FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) }, colors = chipColors())
            }
        }
        when {
            !configured -> EmptyState(icon = Icons.Filled.Apps, title = "Loja indisponível", text = "O servidor ainda não foi configurado. Os recursos locais continuam funcionando.")
            loading && apps.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null && apps.isEmpty() -> Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error ?: "", color = DangerRed)
                TextButton(onClick = { rvm.refresh() }) { Text("Tentar de novo") }
            }
            shown.isEmpty() -> EmptyState(icon = Icons.Filled.Apps, title = "Nada por aqui ainda", text = "Quando o administrador publicar aplicativos, eles aparecem aqui automaticamente.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                items(shown, key = { it.id }) { a -> StoreCard(a) { rvm.selectedId.value = a.id } }
            }
        }
    }
}

@Composable
private fun StoreCard(a: RemoteApp, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverImage(a.coverUrl, Modifier.size(72.dp), a.name)
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(a.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(a.category, a.pkgType, a.version).filter { it.isNotBlank() }.joinToString(" • "), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                if (a.description.isNotBlank()) Text(a.description, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun StoreDetail(a: RemoteApp, fvm: FtpSendViewModel, vm: AppViewModel, onBack: () -> Unit) {
    var showSend by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("← Voltar à loja") }
        CoverImage(a.coverUrl, Modifier.fillMaxWidth().height(200.dp), a.name)
        Text(a.name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(listOf(a.category, a.pkgType, "PS4").joinToString(" • "), color = TextSecondary)
        if (a.description.isNotBlank()) Text(a.description)
        SectionCard {
            if (a.version.isNotBlank()) InfoRow("Versão", a.version)
            if (a.contentId.isNotBlank()) InfoRow("Identificador", a.contentId)
            if (a.sizeBytes > 0) InfoRow("Tamanho", formatSize(a.sizeBytes))
            if (a.developer.isNotBlank()) InfoRow("Desenvolvedor", a.developer)
            if (a.compat.isNotBlank()) InfoRow("Compatibilidade", a.compat)
            if (a.info.isNotBlank()) InfoRow("Informações", a.info)
        }
        Button(
            onClick = {
                fvm.prefillHost(vm.consoles.value.firstOrNull { it.id == vm.selectedConsoleId.value }?.ip ?: vm.consoles.value.firstOrNull()?.ip)
                fvm.reset()
                showSend = true
            },
            enabled = a.pkgUrl.startsWith("https://"),
            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(20.dp))
            Text("  Enviar para o PS4", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (!a.pkgUrl.startsWith("https://")) Text("Este item ainda não tem link de PKG.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        Text(
            "O envio grava o PKG na pasta escolhida do PS4 por FTP. Depois, instale pelo menu do próprio PS4 (Pacotes). " +
                "O app não instala sozinho.",
            color = TextSecondary, style = MaterialTheme.typography.bodySmall,
        )
    }
    if (showSend) FtpSendDialog(a, fvm) { showSend = false }
}

@Composable
fun FtpSendDialog(a: RemoteApp, fvm: FtpSendViewModel, onClose: () -> Unit) {
    val state by fvm.state.collectAsStateWithLifecycle()
    val sent by fvm.sent.collectAsStateWithLifecycle()
    val total by fvm.total.collectAsStateWithLifecycle()
    val error by fvm.error.collectAsStateWithLifecycle()
    val host by fvm.host.collectAsStateWithLifecycle()
    val port by fvm.port.collectAsStateWithLifecycle()
    val dir by fvm.dir.collectAsStateWithLifecycle()
    val name by fvm.fileName.collectAsStateWithLifecycle()
    val history by fvm.history.collectAsStateWithLifecycle()
    val active = fvm.running
    val frac = if (total > 0) (sent.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

    AlertDialog(
        onDismissRequest = { if (!active) onClose() },
        title = { Text("Enviar para o PS4") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(a.name, fontWeight = FontWeight.Bold)
                if (state == SendState.IDLE || state == SendState.ERROR || state == SendState.CANCELLED) {
                    OutlinedTextField(host, { fvm.host.value = it.trim() }, label = { Text("IP do PS4") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            port.toString(), { fvm.port.value = it.filter(Char::isDigit).take(5).toIntOrNull() ?: 0 },
                            label = { Text("Porta FTP") }, singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors(),
                        )
                        OutlinedTextField(dir, { fvm.dir.value = it }, label = { Text("Pasta no PS4") }, singleLine = true, modifier = Modifier.weight(1.5f), colors = fieldColors())
                    }
                    Text("Padrões: porta 2121 e pasta /data/pkg (não verificados em todos os setups). Ajuste se o seu PS4 usar outros valores. O FTP do GoldHEN precisa estar ativo.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(name, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("Estado: ${state.label}", fontWeight = FontWeight.SemiBold,
                        color = when (state) { SendState.DONE -> SuccessGreen; SendState.ERROR -> DangerRed; else -> MaterialTheme.colorScheme.onBackground })
                    if (state == SendState.SENDING || state == SendState.DONE) {
                        LinearProgressIndicator(progress = { if (state == SendState.DONE) 1f else frac }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                        Text(
                            "${if (state == SendState.DONE) 100 else (frac * 100).toInt()}%  •  ${formatSize(sent)}" + if (total > 0) " de ${formatSize(total)}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else if (active) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                    if (state == SendState.DONE) Text("Concluído. Abra o menu do PS4 e instale o pacote (Notificações/Pacotes).", style = MaterialTheme.typography.bodySmall)
                }
                if (error != null) Text(error ?: "", color = DangerRed)
                if (history.isNotEmpty() && !active) {
                    Text("Histórico recente", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    history.take(4).forEach {
                        Text("${it.name} • ${it.state} • ${formatDate(it.at)}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                    }
                }
            }
        },
        confirmButton = {
            when {
                active -> TextButton(onClick = { fvm.cancel() }) { Text("Cancelar envio", color = DangerRed) }
                state == SendState.DONE -> TextButton(onClick = onClose) { Text("Fechar") }
                else -> Button(onClick = { fvm.start(a) }) { Text(if (state == SendState.IDLE) "Enviar" else "Tentar de novo") }
            }
        },
        dismissButton = { if (!active && state != SendState.DONE) TextButton(onClick = onClose) { Text("Fechar") } },
    )
}
