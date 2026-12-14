package com.dpireborn.app.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dpireborn.app.util.CrashLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AuthState {
    data object Checking : AuthState
    data object Gate : AuthState                         // mostra a tela de entrada
    data object Guest : AuthState                        // "Continuar sem conta"
    data class SignedIn(val profile: Profile) : AuthState
}

enum class NameCheck { IDLE, CHECKING, FREE, TAKEN, INVALID, UNKNOWN }

class AuthViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AuthRepository(app)
    val state = MutableStateFlow<AuthState>(AuthState.Checking)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val nameCheck = MutableStateFlow(NameCheck.IDLE)
    val notice = MutableStateFlow<String?>(null)
    private var checkJob: Job? = null

    init {
        viewModelScope.launch {
            val p = if (repo.configured) withContext(Dispatchers.IO) { runCatching { repo.restore() }.getOrNull() } else null
            state.value = if (p != null) AuthState.SignedIn(p) else AuthState.Gate
        }
    }

    val isOwner: Boolean get() = (state.value as? AuthState.SignedIn)?.profile?.isOwner == true

    fun clearError() { error.value = null }

    fun guest() { error.value = null; state.value = AuthState.Guest }
    fun openGate() { error.value = null; state.value = AuthState.Gate }

    fun checkName(raw: String) {
        checkJob?.cancel()
        if (raw.isBlank()) { nameCheck.value = NameCheck.IDLE; return }
        if (!UsernameRules.valid(raw)) { nameCheck.value = NameCheck.INVALID; return }
        nameCheck.value = NameCheck.CHECKING
        checkJob = viewModelScope.launch {
            delay(450)
            nameCheck.value = try {
                if (withContext(Dispatchers.IO) { repo.usernameAvailable(raw) }) NameCheck.FREE else NameCheck.TAKEN
            } catch (e: Exception) { NameCheck.UNKNOWN }
        }
    }

    fun login(user: String, pass: String) {
        if (user.isBlank() || pass.isEmpty()) { error.value = "Preencha usuário e senha."; return }
        run { repo.signIn(user, pass) }
    }

    fun register(user: String, pass: String, confirm: String) {
        val msg = when {
            !UsernameRules.valid(user) -> "Usuário: 3 a 20 caracteres, só letras minúsculas, números e _."
            pass.length < 8 -> "A senha precisa ter pelo menos 8 caracteres."
            pass != confirm -> "As senhas não são iguais."
            nameCheck.value == NameCheck.TAKEN -> "Esse nome de usuário já está em uso."
            else -> null
        }
        if (msg != null) { error.value = msg; return }
        run { repo.signUp(user, pass) }
    }

    private fun run(block: () -> Profile) {
        if (busy.value) return
        busy.value = true
        error.value = null
        viewModelScope.launch {
            try {
                val p = withContext(Dispatchers.IO) { block() }
                state.value = AuthState.SignedIn(p)
            } catch (e: ApiException) {
                error.value = e.message
            } catch (e: Exception) {
                CrashLog.log("auth", "falha inesperada", e)
                error.value = "Algo deu errado. Tente novamente."
            } finally {
                busy.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.signOut() }
            state.value = AuthState.Gate
        }
    }
}
