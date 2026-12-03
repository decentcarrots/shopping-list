package app.shopping.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Patterns
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.shopping.R
import app.shopping.data.Provider
import app.shopping.ui.theme.LocalAppColors

/** Centred, scrollable, inset-aware column used by the sign-in screens. */
@Composable
fun FormPage(content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
private fun Message(text: String?) {
    if (text != null) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.text,
            modifier = Modifier.testTag("message"))
    }
}

@Composable
private fun Busy(label: String) {
    val c = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = c.text, trackColor = c.divider, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.secondary)
    }
}

@Composable
fun SetupScreen(onChoose: (Provider) -> Unit) {
    val c = LocalAppColors.current
    FormPage {
        androidx.compose.material3.Icon(
            painterResource(R.drawable.ic_basket), contentDescription = null, tint = c.text,
            modifier = Modifier.size(72.dp).align(Alignment.CenterHorizontally),
        )
        Text("Shopping", style = MaterialTheme.typography.headlineMedium, color = c.text,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Text("Where does your list live?", style = MaterialTheme.typography.bodyLarge, color = c.secondary,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(8.dp))
        PillButton("Google Keep", { onChoose(Provider.KEEP) }, Modifier.fillMaxWidth().testTag("choose_keep"))
        PillButton("Todoist", { onChoose(Provider.TODOIST) }, Modifier.fillMaxWidth().testTag("choose_todoist"))
    }
}

@Composable
fun KeepLoginScreen(
    initialEmail: String,
    busy: Boolean,
    message: String?,
    onSignIn: (email: String, oauthToken: String?, password: String?) -> Unit,
    onBack: () -> Unit,
) {
    val c = LocalAppColors.current
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var password by rememberSaveable { mutableStateOf("") }
    var usePassword by rememberSaveable { mutableStateOf(false) }
    var showWeb by rememberSaveable { mutableStateOf(false) }
    val emailOk = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()

    if (showWeb) {
        GoogleWebSignIn(
            onToken = { token ->
                showWeb = false
                onSignIn(email.trim(), token, null)
            },
            onCancel = { showWeb = false },
        )
        return
    }

    BackHandler(onBack = onBack)
    FormPage {
        Text("Sign in to Google Keep", style = MaterialTheme.typography.headlineMedium, color = c.text)
        Text("Use a spare Google account while testing. The app keeps a Google token on this phone.",
            style = MaterialTheme.typography.bodyMedium, color = c.secondary)
        LineField(email, { email = it }, "Email address", Modifier.fillMaxWidth(),
            imeAction = if (usePassword) ImeAction.Next else ImeAction.Done, keyboardType = KeyboardType.Email,
            testTag = "email")
        if (!usePassword) {
            PillButton("Sign in with Google", { showWeb = true }, Modifier.fillMaxWidth().testTag("google_sign_in"),
                enabled = emailOk && !busy, filled = true)
            TextAction("Use an app password instead", { usePassword = true }, Modifier.testTag("use_password"))
        } else {
            LineField(password, { password = it }, "App password", Modifier.fillMaxWidth(), password = true,
                keyboardType = KeyboardType.Password,
                onSubmit = { if (emailOk && password.isNotEmpty()) onSignIn(email.trim(), null, password) },
                testTag = "password")
            PillButton("Sign in", { onSignIn(email.trim(), null, password) }, Modifier.fillMaxWidth().testTag("password_sign_in"),
                enabled = emailOk && password.isNotEmpty() && !busy, filled = true)
            TextAction("Sign in with Google instead", { usePassword = false })
        }
        if (busy) Busy("Signing in…")
        Message(message)
        TextAction("Choose a different service", onBack)
    }
}

/** Google's embedded sign-in page; reads the oauth_token cookie when it appears. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GoogleWebSignIn(onToken: (String) -> Unit, onCancel: () -> Unit) {
    val c = LocalAppColors.current
    BackHandler(onBack = onCancel)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextAction("Cancel", onCancel)
            Text("Google sign-in", style = MaterialTheme.typography.titleMedium, color = c.text)
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val cookies = CookieManager.getInstance()
                cookies.removeAllCookies(null)
                cookies.flush()
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    cookies.setAcceptThirdPartyCookies(this, true)
                    var done = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) = Unit
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (done) return
                            val token = cookies.getCookie("https://accounts.google.com")
                                ?.split(";")
                                ?.map { it.trim() }
                                ?.firstOrNull { it.startsWith("oauth_token=") }
                                ?.removePrefix("oauth_token=")
                            if (!token.isNullOrEmpty()) {
                                done = true
                                onToken(token)
                            }
                        }
                    }
                    loadUrl("https://accounts.google.com/EmbeddedSetup")
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

@Composable
fun TodoistLoginScreen(busy: Boolean, message: String?, onConnect: (String) -> Unit, onBack: () -> Unit) {
    val c = LocalAppColors.current
    var token by rememberSaveable { mutableStateOf("") }
    BackHandler(onBack = onBack)
    FormPage {
        Text("Connect Todoist", style = MaterialTheme.typography.headlineMedium, color = c.text)
        Text("Paste your personal API token. In Todoist open Settings › Integrations › Developer.",
            style = MaterialTheme.typography.bodyMedium, color = c.secondary)
        LineField(token, { token = it }, "API token", Modifier.fillMaxWidth(), password = true,
            keyboardType = KeyboardType.Password,
            onSubmit = { if (token.isNotBlank()) onConnect(token) }, testTag = "todoist_token")
        PillButton("Connect", { onConnect(token) }, Modifier.fillMaxWidth().testTag("todoist_connect"),
            enabled = token.isNotBlank() && !busy, filled = true)
        if (busy) Busy("Checking token…")
        Message(message)
        TextAction("Choose a different service", onBack)
    }
}
