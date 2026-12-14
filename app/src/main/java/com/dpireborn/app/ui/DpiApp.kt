package com.dpireborn.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dpireborn.app.AppViewModel
import com.dpireborn.app.apps.AppsViewModel
import com.dpireborn.app.auth.AuthState
import com.dpireborn.app.auth.AuthViewModel
import com.dpireborn.app.ps4.FtpSendViewModel
import com.dpireborn.app.remote.RemoteViewModel
import com.dpireborn.app.catalog.CatalogViewModel
import com.dpireborn.app.ps4.YtAdblockViewModel
import com.dpireborn.app.ui.theme.BgBlack
import com.dpireborn.app.ui.theme.DpiTheme
import com.dpireborn.app.ui.theme.SurfaceDark
import com.dpireborn.app.ui.theme.TextSecondary
import com.dpireborn.app.ui.theme.accentColor

private data class NavTab(val key: String, val label: String, val icon: ImageVector)

private val baseTabs = listOf(
    NavTab("home", "Início", Icons.Filled.Home),
    NavTab("files", "Arquivos", Icons.Filled.FolderOpen),
    NavTab("apps", "Apps", Icons.Filled.Apps),
)
private val ownerTab = NavTab("owner", "Owner", Icons.Filled.AdminPanelSettings)
private val settingsTab = NavTab("settings", "Config.", Icons.Filled.Settings)

@Composable
fun DpiApp(vm: AppViewModel) {
    val auth: AuthViewModel = viewModel()
    val accentKey0 by vm.accent.collectAsStateWithLifecycle()
    val authState by auth.state.collectAsStateWithLifecycle()
    DpiTheme(accent = accentColor(accentKey0)) {
        when (authState) {
            AuthState.Checking -> androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().androidx_bg(), contentAlignment = androidx.compose.ui.Alignment.Center
            ) { BrandLogo() }
            AuthState.Gate -> AuthScreen(auth)
            else -> MainShell(vm, auth)
        }
    }
}

private fun Modifier.androidx_bg(): Modifier = this.then(Modifier.background(BgBlack))

@Composable
private fun MainShell(vm: AppViewModel, auth: AuthViewModel) {
    val authState by auth.state.collectAsStateWithLifecycle()
    val profile = (authState as? AuthState.SignedIn)?.profile
    val isOwner = profile?.isOwner == true
    val rvm: RemoteViewModel = viewModel()
    val fvm: FtpSendViewModel = viewModel()
    LaunchedEffect(isOwner, profile?.username) { rvm.bind(auth.repo, isOwner) }
    val navTabs = remember(isOwner) { baseTabs + (if (isOwner) listOf(ownerTab) else emptyList()) + settingsTab }
    val avm: AppsViewModel = viewModel()
    val cvm: CatalogViewModel = viewModel()
    val yt: YtAdblockViewModel = viewModel()
    val accentKey by vm.accent.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val accent = accentColor(accentKey)

    run {
        var tabKey by rememberSaveable { mutableStateOf("home") }
        val tab = navTabs.indexOfFirst { it.key == tabKey }.let { if (it < 0) 0 else it }
        var homeSub by rememberSaveable { mutableIntStateOf(0) }
        var showChangelog by rememberSaveable { mutableStateOf(false) }
        val holder = rememberSaveableStateHolder()
        val snackbar = remember { SnackbarHostState() }

        LaunchedEffect(Unit) {
            vm.messages.collect { snackbar.showSnackbar(it) }
        }
        LaunchedEffect(Unit) { avm.messages.collect { snackbar.showSnackbar(it) } }
        LaunchedEffect(Unit) { rvm.messages.collect { snackbar.showSnackbar(it) } }
        LaunchedEffect(Unit) { avm.sendRequests.collect { vm.sendDownloaded(it) } }
        val showPicker by vm.showPicker.collectAsStateWithLifecycle()
        val showBrowser by vm.showBrowser.collectAsStateWithLifecycle()
        val treeLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
        ) { uri -> if (uri != null) vm.addFolder(uri) }
        val docLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
        ) { uri -> if (uri != null) vm.importPkg(uri) }
        if (showPicker) {
            FolderChoiceDialog(
                onTree = {
                    vm.showPicker.value = false
                    try {
                        treeLauncher.launch(null)
                    } catch (e: Exception) {
                        com.dpireborn.app.util.CrashLog.log("saf", "seletor de pastas indisponível", e)
                        vm.messages.tryEmit("Este aparelho não abriu o seletor de pastas. Use o navegador de pastas do app.")
                    }
                },
                onBrowser = {
                    vm.showPicker.value = false
                    vm.showBrowser.value = true
                },
                onDocument = {
                    vm.showPicker.value = false
                    try {
                        docLauncher.launch(arrayOf("*/*"))
                    } catch (e: Exception) {
                        com.dpireborn.app.util.CrashLog.log("saf", "seletor de arquivos indisponível", e)
                        vm.messages.tryEmit("Este aparelho não abriu o seletor de arquivos.")
                    }
                },
                onDismiss = { vm.showPicker.value = false },
            )
        }
        if (showBrowser) FolderPickerDialog(vm) { vm.showBrowser.value = false }

        Scaffold(
            containerColor = BgBlack,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = SurfaceDark) {
                    navTabs.forEachIndexed { index, t ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tabKey = navTabs[index].key },
                            icon = {
                                if (navTabs[index].key == "home" && active.isNotEmpty()) {
                                    BadgedBox(badge = { Badge { Text(active.size.toString()) } }) {
                                        Icon(t.icon, contentDescription = t.label)
                                    }
                                } else {
                                    Icon(t.icon, contentDescription = t.label)
                                }
                            },
                            label = { Text(t.label, maxLines = 1, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = androidx.compose.ui.graphics.Color.White,
                                selectedTextColor = accent,
                                indicatorColor = accent.copy(alpha = 0.35f),
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                Crossfade(targetState = tab, animationSpec = tween(180), label = "tabs") { current ->
                    holder.SaveableStateProvider(current) {
                        when (navTabs[current].key) {
                            "home" -> HomeScreen(vm, homeSub) { homeSub = it }
                            "files" -> FilesHubScreen(vm) { homeSub = 2; tabKey = "home" }
                            "apps" -> AppsScreen(cvm, avm, vm, yt, rvm, fvm, auth.repo.configured)
                            "owner" -> if (isOwner) OwnerScreen(rvm, profile?.username ?: "") else HomeScreen(vm, homeSub) { homeSub = it }
                            else -> if (showChangelog) ChangelogScreen { showChangelog = false } else Column(Modifier.fillMaxSize()) {
                                AccountCard(profile?.username, isOwner, onLogin = { auth.openGate() }, onLogout = { auth.logout() })
                                Box(Modifier.weight(1f)) { SettingsScreen(vm) { showChangelog = true } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountCard(username: String?, owner: Boolean, onLogin: () -> Unit, onLogout: () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        SectionCard {
            Text("Conta", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            if (username == null) {
                Text("Você está usando o app sem conta.", color = TextSecondary)
                androidx.compose.material3.Button(onClick = onLogin) { Text("Entrar ou criar conta") }
            } else {
                Text(if (owner) "$username • Owner" else username, color = TextSecondary)
                androidx.compose.material3.OutlinedButton(onClick = onLogout) { Text("Sair") }
            }
        }
    }
}
