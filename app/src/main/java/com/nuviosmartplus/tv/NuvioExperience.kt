package com.nuviosmartplus.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun NuvioExperience() {
    val context = LocalContext.current.applicationContext
    val account = remember { NuvioAccount(context) }
    val scope = rememberCoroutineScope()
    var restoring by remember { mutableStateOf(true) }
    var signedIn by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var demo by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<NuvioProfile?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(account) {
        val result = tryAction { account.restore() }
        signedIn = result.getOrDefault(false)
        if (result.isFailure) message = "Não foi possível recuperar a sessão. Entre novamente."
        restoring = false
    }

    val expired = {
        profile = null
        signedIn = false
        message = "Sua sessão expirou. Entre novamente."
    }

    val signOut: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                val result = tryAction { account.signOut() }
                if (result.isSuccess) {
                    signedIn = false
                    profile = null
                    message = if (result.getOrThrow()) null else
                        "Sessão removida da TV. O servidor não respondeu à solicitação de saída."
                } else {
                    message = "Não foi possível encerrar a sessão. Tente de novo."
                }
                busy = false
            }
        }
    }

    when {
        restoring -> TvPage("Nuvio Smart Plus") { Status("Carregando sua sessão…") }
        demo -> DemoExperience { demo = false }
        !signedIn -> SignInPage(busy, message, { demo = true }) { email, password ->
            if (!busy) {
                busy = true
                message = null
                scope.launch {
                    val result = tryAction { account.signIn(email, password) }
                    signedIn = result.isSuccess
                    message = when (val error = result.exceptionOrNull()) {
                        null -> null
                        is ResponseError -> when (error.status) {
                            400, 401, 403 -> "O Nuvio recusou a entrada. Confira o e-mail e a senha."
                            429 -> "Muitas tentativas. Aguarde e tente novamente."
                            else -> "O serviço Nuvio está indisponível. Tente novamente."
                        }
                        else -> "Não foi possível entrar no Nuvio. Confira a conexão e tente de novo."
                    }
                    busy = false
                }
            }
        }
        profile == null -> ProfilePage(account, busy, message, expired, signOut, onDemo = { demo = true }) {
            message = null
            profile = it
        }
        else -> profile?.let { current ->
            key(current.index) {
                NuvioBrowse(account, current, expired) { profile = null }
            }
        }
    }
}

@Composable
private fun SignInPage(
    busy: Boolean,
    message: String?,
    onDemo: () -> Unit,
    onSignIn: (String, String) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var missing by remember { mutableStateOf(false) }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        missing = email.isBlank() || password.isEmpty()
        if (!missing && !busy) {
            keyboard?.hide()
            onSignIn(email, password)
            password = ""
        }
    }
    TvPage("Nuvio Smart Plus") {
        Status("Entre com a sua conta Nuvio para acessar perfis e addons.")
        AccountField("E-mail", email, { email = it }, emailFocus, false, busy) {
            passwordFocus.requestFocus()
        }
        AccountField("Senha", password, { password = it }, passwordFocus, true, busy, submit)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TvButton(if (busy) "Entrando…" else "Entrar", submit)
            TvButton("Abrir demonstração", { if (!busy) onDemo() })
        }
        if (missing) Status("Preencha o e-mail e a senha.") else message?.let { Status(it) }
    }
    LaunchedEffect(Unit) { emailFocus.requestFocus() }
}

@Composable
private fun AccountField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    focus: FocusRequester,
    secret: Boolean,
    busy: Boolean,
    onSubmit: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(10.dp)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Muted, fontSize = 14.sp)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
                .focusRequester(focus).onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.key != Key.DirectionCenter || busy) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyUp) keyboard?.show()
                    true
                },
            readOnly = busy,
            singleLine = true,
            textStyle = TextStyle(color = Paper, fontSize = 18.sp),
            cursorBrush = SolidColor(Mint),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (secret) KeyboardType.Password else KeyboardType.Email,
                imeAction = if (secret) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onNext = { onSubmit() }, onDone = { onSubmit() }),
            decorationBox = { field ->
                Box(Modifier.background(Panel, shape).border(2.dp, if (focused) Mint else Panel, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp)) { field() }
            },
        )
    }
}

@Composable
private fun ProfilePage(
    account: NuvioAccount,
    busy: Boolean,
    message: String?,
    onExpired: () -> Unit,
    onSignOut: () -> Unit,
    onDemo: () -> Unit,
    onChoose: (NuvioProfile) -> Unit,
) {
    var profiles by remember { mutableStateOf<List<NuvioProfile>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }
    val actionFocus = remember { FocusRequester() }
    val firstProfile = profiles?.firstOrNull { !it.pinEnabled }

    LaunchedEffect(refresh) {
        error = null
        val result = tryAction { account.profiles() }
        when (result.exceptionOrNull()) {
            null -> profiles = result.getOrThrow()
            is SignInRequired -> onExpired()
            else -> error = "Não foi possível carregar os perfis."
        }
    }
    TvPage("Escolha um perfil") {
        if (profiles == null && error == null) Status("Carregando perfis…")
        if (profiles?.isEmpty() == true) Status("A conta ainda não tem perfis sincronizados.")
        profiles.orEmpty().forEach { profile ->
            key(profile.index) {
                if (profile.pinEnabled) {
                    Status("${profile.name} · perfil com PIN")
                } else {
                    TvButton(profile.name, { if (!busy) onChoose(profile) },
                        if (profile == firstProfile) Modifier.focusRequester(actionFocus) else Modifier)
                }
            }
        }
        error?.let {
            Status(it)
            TvButton("Tentar novamente", { refresh++ })
        }
        message?.let { Status(it) }
        TvButton("Abrir demonstração", { if (!busy) onDemo() })
        TvButton(
            if (busy) "Saindo…" else "Sair da conta", onSignOut,
            if (firstProfile == null) Modifier.focusRequester(actionFocus) else Modifier,
        )
    }
    LaunchedEffect(firstProfile) { actionFocus.requestFocus() }
}

@Composable
internal fun TvPage(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Ink).imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(title, color = Paper, fontSize = 32.sp)
        content()
    }
}

@Composable
internal fun Status(message: String) {
    Text(message, color = Muted, fontSize = 17.sp)
}

internal suspend fun <T> tryAction(action: suspend () -> T): Result<T> = try {
    Result.success(action())
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    Result.failure(error)
}
