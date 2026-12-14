package com.dpireborn.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dpireborn.app.auth.AuthViewModel
import com.dpireborn.app.auth.NameCheck
import com.dpireborn.app.ui.theme.BgBlack
import com.dpireborn.app.ui.theme.DangerRed
import com.dpireborn.app.ui.theme.SuccessGreen
import com.dpireborn.app.ui.theme.TextSecondary

private enum class Mode { LOGIN, REGISTER, FORGOT }

@Composable
fun BrandLogo(size: Int = 84) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .background(Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF3B0764))), RoundedCornerShape((size / 4).dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text("DPI", color = Color.White, fontWeight = FontWeight.Black, fontSize = (size / 3).sp)
    }
}

@Composable
fun AuthScreen(avm: AuthViewModel) {
    var mode by rememberSaveable { mutableStateOf(Mode.LOGIN) }
    val busy by avm.busy.collectAsStateWithLifecycle()
    val error by avm.error.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1B0B3A), BgBlack, BgBlack)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            BrandLogo()
            Spacer(Modifier.height(12.dp))
            Text("DPI Reborn", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text("Organize e envie PKGs ao seu PS4", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(24.dp))

            AnimatedContent(
                targetState = mode,
                transitionSpec = { (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut() },
                label = "authmode",
            ) { m ->
                Column(modifier = Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (m) {
                        Mode.LOGIN -> LoginForm(avm, busy, { mode = Mode.REGISTER }, { mode = Mode.FORGOT })
                        Mode.REGISTER -> RegisterForm(avm, busy) { mode = Mode.LOGIN }
                        Mode.FORGOT -> ForgotPanel { mode = Mode.LOGIN }
                    }
                }
            }

            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().background(DangerRed.copy(alpha = 0.12f), RoundedCornerShape(12.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Error, contentDescription = null, tint = DangerRed, modifier = Modifier.size(20.dp))
                    Text(error ?: "", color = DangerRed, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(20.dp))
            if (!avm.repo.configured) {
                Text(
                    "O servidor de contas ainda não foi configurado neste app. Você pode continuar sem conta.",
                    color = TextSecondary, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = { focus.clearFocus(); avm.guest() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Continuar sem conta", fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(8.dp))
            Text(
                "Sem conta você usa todos os recursos locais. A conta libera o catálogo do servidor com sua sessão.",
                color = TextSecondary, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PasswordField(
    label: String, value: String, onChange: (String) -> Unit, imeAction: ImeAction, onDone: () -> Unit = {},
) {
    var show by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { focus.moveFocus(FocusDirection.Down) },
            onDone = { focus.clearFocus(); onDone() },
        ),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (show) "Ocultar senha" else "Mostrar senha")
            }
        },
    )
}

@Composable
private fun SubmitButton(text: String, busy: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color.White)
        else Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun LoginForm(avm: AuthViewModel, busy: Boolean, onRegister: () -> Unit, onForgot: () -> Unit) {
    var user by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = user, onValueChange = { user = it; avm.clearError() }, label = { Text("Usuário ou e-mail") }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
    )
    PasswordField("Senha", pass, { pass = it; avm.clearError() }, ImeAction.Done) { avm.login(user, pass) }
    SubmitButton("Entrar", busy) { focus.clearFocus(); avm.login(user, pass) }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = onForgot) { Text("Esqueci minha senha") }
        TextButton(onClick = onRegister) { Text("Criar conta", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun RegisterForm(avm: AuthViewModel, busy: Boolean, onBack: () -> Unit) {
    var user by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val check by avm.nameCheck.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = user, onValueChange = { user = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' }; avm.clearError(); avm.checkName(user) },
        label = { Text("Nome de usuário") }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
        trailingIcon = {
            when (check) {
                NameCheck.CHECKING -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                NameCheck.FREE -> Icon(Icons.Filled.CheckCircle, contentDescription = "Disponível", tint = SuccessGreen)
                NameCheck.TAKEN, NameCheck.INVALID -> Icon(Icons.Filled.Error, contentDescription = "Indisponível", tint = DangerRed)
                else -> {}
            }
        },
        supportingText = {
            Text(
                when (check) {
                    NameCheck.FREE -> "Disponível"
                    NameCheck.TAKEN -> "Esse nome já está em uso"
                    NameCheck.INVALID -> "3 a 20 caracteres: letras, números e _"
                    NameCheck.UNKNOWN -> "Não deu para verificar agora; verificamos ao criar"
                    else -> "Letras minúsculas, números e _ (3 a 20)"
                }
            )
        },
    )
    PasswordField("Senha (mín. 8 caracteres)", pass, { pass = it; avm.clearError() }, ImeAction.Next)
    PasswordField("Confirmar senha", confirm, { confirm = it; avm.clearError() }, ImeAction.Done) { avm.register(user, pass, confirm) }
    if (confirm.isNotEmpty() && confirm != pass) {
        Text("As senhas não são iguais", color = DangerRed, style = MaterialTheme.typography.bodySmall)
    }
    SubmitButton("Criar conta", busy) { focus.clearFocus(); avm.register(user, pass, confirm) }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onBack) { Text("Já tenho conta: voltar ao login") }
    }
}

@Composable
private fun ForgotPanel(onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Recuperar senha", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(
            "As contas do DPI Reborn usam só usuário e senha, sem e-mail real. Por isso não existe recuperação automática. " +
                "Se você perdeu a senha, peça ao administrador para apagar a conta e crie-a de novo.",
            color = TextSecondary,
        )
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("Voltar ao login") }
    }
}
