package com.alladmin.hub.ui.webview

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.alladmin.hub.domain.UrlNormalizer
import com.alladmin.hub.ui.theme.EmeraldSuccess
import org.json.JSONObject

private data class PendingCredentials(
    val username: String,
    val password: String,
    val isUpdate: Boolean
)

private class AdminAuthBridge(
    private val onCaptured: (username: String, password: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onCredentialsSubmitted(username: String?, password: String?) {
        val pass = password.orEmpty()
        if (pass.isEmpty()) return
        val user = username.orEmpty().trim()
        mainHandler.post { onCaptured(user, pass) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AdminWebViewScreen(
    siteName: String,
    initialUrl: String,
    savedUsername: String,
    savedPassword: String,
    onSaveCredentials: (username: String, password: String) -> Unit,
    onClose: () -> Unit,
    onOpenExternal: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val latestSavedUsername by rememberUpdatedState(savedUsername)
    val latestSavedPassword by rememberUpdatedState(savedPassword)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var pageTitle by remember { mutableStateOf(siteName) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }

    var pendingCreds by remember { mutableStateOf<PendingCredentials?>(null) }
    var showCredsDialog by remember { mutableStateOf(false) }

    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    val authBridge = remember {
        AdminAuthBridge { capturedUser, capturedPass ->
            val currentPass = latestSavedPassword
            val currentUser = latestSavedUsername
            val changed = capturedPass != currentPass ||
                (capturedUser.isNotEmpty() && capturedUser != currentUser)
            if (changed) {
                pendingCreds = PendingCredentials(
                    username = capturedUser.ifBlank { currentUser },
                    password = capturedPass,
                    isUpdate = currentPass.isNotEmpty()
                )
            }
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            CookieManager.getInstance().flush()
            webViewRef?.destroy()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, contentDescription = "إغلاق")
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pageTitle.ifBlank { siteName },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (currentUrl.startsWith("https://", ignoreCase = true)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = EmeraldSuccess,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = UrlNormalizer.extractDomain(currentUrl),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(onClick = { showCredsDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = "كلمة المرور المحفوظة",
                                tint = if (savedPassword.isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "تحديث")
                        }
                        IconButton(onClick = { onOpenExternal(currentUrl) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "فتح خارجياً")
                        }
                    }

                    // Save / Update Password Prompt Banner
                    AnimatedVisibility(visible = pendingCreds != null) {
                        pendingCreds?.let { creds ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (creds.isUpdate) {
                                        "تم تغيير كلمة المرور، هل تريد تحديثها؟"
                                    } else {
                                        "هل تريد حفظ كلمة المرور لهذا الموقع؟"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { pendingCreds = null }) {
                                    Text("تجاهل")
                                }
                                Button(
                                    onClick = {
                                        onSaveCredentials(creds.username, creds.password)
                                        pendingCreds = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text("حفظ", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = canGoBack,
                        onClick = { webViewRef?.goBack() }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "السابق")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { clipboard.setText(AnnotatedString(currentUrl)) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ الرابط")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        enabled = canGoForward,
                        onClick = { webViewRef?.goForward() }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "التالي")
                    }
                }
            }
        }
    ) { innerPadding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(MaterialTheme.colorScheme.background),
            factory = { context ->
                WebView(context).apply {
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.setSupportMultipleWindows(false)

                    addJavascriptInterface(authBridge, "AdminHubAuth")

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean = false

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            if (url != null) currentUrl = url
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (url != null) currentUrl = url
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                            cookieManager.flush()
                            view?.evaluateJavascript(
                                buildAutofillAndWatchScript(latestSavedUsername, latestSavedPassword),
                                null
                            )
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }

                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            if (!title.isNullOrBlank()) pageTitle = title
                        }

                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?
                        ): Boolean {
                            pendingFileCallback?.onReceiveValue(null)
                            pendingFileCallback = filePathCallback
                            fileChooserLauncher.launch(arrayOf("*/*"))
                            return true
                        }
                    }

                    loadUrl(initialUrl)
                    webViewRef = this
                }
            }
        )
    }

    if (showCredsDialog) {
        SavedCredentialsDialog(
            siteName = siteName,
            initialUsername = savedUsername,
            initialPassword = savedPassword,
            onDismiss = { showCredsDialog = false },
            onSave = { user, pass ->
                onSaveCredentials(user, pass)
                webViewRef?.evaluateJavascript(buildAutofillOnlyScript(user, pass), null)
                showCredsDialog = false
            },
            onFillNow = { user, pass ->
                webViewRef?.evaluateJavascript(buildAutofillOnlyScript(user, pass), null)
                showCredsDialog = false
            },
            onCopyPassword = { pass ->
                clipboard.setText(AnnotatedString(pass))
            }
        )
    }
}

@Composable
private fun SavedCredentialsDialog(
    siteName: String,
    initialUsername: String,
    initialPassword: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onFillNow: (String, String) -> Unit,
    onCopyPassword: (String) -> Unit
) {
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf(initialPassword) }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("بيانات الدخول - $siteName", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("اسم المستخدم / الإيميل") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("كلمة المرور") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "إظهار أو إخفاء"
                                )
                            }
                            if (password.isNotEmpty()) {
                                IconButton(onClick = { onCopyPassword(password) }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ")
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (password.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onFillNow(username, password) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تعبئة تلقائية الآن")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(username, password) }) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}

private fun buildAutofillOnlyScript(username: String, password: String): String {
    val u = JSONObject.quote(username)
    val p = JSONObject.quote(password)
    return """
        (function() {
            function setNativeValue(el, val) {
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                if (setter && setter.set) {
                    setter.set.call(el, val);
                } else {
                    el.value = val;
                }
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
            }
            var passInputs = document.querySelectorAll('input[type="password"]');
            var passVal = $p;
            var userVal = $u;
            if (passInputs.length > 0 && passVal) {
                setNativeValue(passInputs[0], passVal);
            }
            if (userVal) {
                var userInput = document.querySelector('input[type="email"], input[name*="user" i], input[name*="email" i], input[type="text"]');
                if (userInput) setNativeValue(userInput, userVal);
            }
        })();
    """.trimIndent()
}

private fun buildAutofillAndWatchScript(username: String, password: String): String {
    val u = JSONObject.quote(username)
    val p = JSONObject.quote(password)
    return """
        (function() {
            function setNativeValue(el, val) {
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                if (setter && setter.set) {
                    setter.set.call(el, val);
                } else {
                    el.value = val;
                }
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
            }
            function tryFill() {
                var passInputs = document.querySelectorAll('input[type="password"]');
                var passVal = $p;
                var userVal = $u;
                if (passInputs.length > 0 && passVal && !passInputs[0].value) {
                    setNativeValue(passInputs[0], passVal);
                }
                if (userVal) {
                    var userInput = document.querySelector('input[type="email"], input[name*="user" i], input[name*="email" i], input[type="text"]');
                    if (userInput && !userInput.value) setNativeValue(userInput, userVal);
                }
            }
            function reportCredentials() {
                if (!window.AdminHubAuth) return;
                var passInputs = Array.prototype.slice.call(document.querySelectorAll('input[type="password"]'));
                if (passInputs.length === 0) return;
                // Prefer last non-empty password field (supports "change password" forms too)
                var chosenPass = '';
                for (var i = passInputs.length - 1; i >= 0; i--) {
                    if (passInputs[i].value && passInputs[i].value.length > 0) {
                        chosenPass = passInputs[i].value;
                        break;
                    }
                }
                if (!chosenPass) return;
                var userInput = document.querySelector('input[type="email"], input[name*="user" i], input[name*="email" i], input[type="text"]');
                var chosenUser = userInput && userInput.value ? userInput.value : '';
                window.AdminHubAuth.onCredentialsSubmitted(chosenUser, chosenPass);
            }
            tryFill();
            setTimeout(tryFill, 600);
            if (!window.__adminHubBound) {
                window.__adminHubBound = true;
                document.addEventListener('submit', function() { reportCredentials(); }, true);
                document.addEventListener('keydown', function(e) {
                    if (e.key === 'Enter') { reportCredentials(); }
                }, true);
                document.addEventListener('click', function(e) {
                    var t = e.target;
                    if (!t) return;
                    var btn = t.closest ? t.closest('button, input[type="submit"]') : null;
                    if (btn) { reportCredentials(); }
                }, true);
            }
        })();
    """.trimIndent()
}
