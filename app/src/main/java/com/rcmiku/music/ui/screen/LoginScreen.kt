package com.rcmiku.music.ui.screen

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.google.zxing.common.BitMatrix
import com.rcmiku.music.R
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.LibraryRefreshBus
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.QrCodeUtils
import com.rcmiku.music.utils.getDeviceID
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.getOrCreatePcDeviceId
import com.rcmiku.ncmapi.api.setStableDeviceId
import com.rcmiku.ncmapi.model.QrLoginStatus
import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.NeteaseClientConfig
import com.rcmiku.ncmapi.utils.json
import com.rcmiku.ncmapi.utils.parseCookieString
import com.rcmiku.ncmapi.utils.parseUserCookieInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val QR_POLL_INTERVAL_MS = 2500L

private sealed interface QrUiState {
    data object Loading : QrUiState
    data class WaitingScan(val unikey: String, val qrUrl: String, val matrix: BitMatrix) : QrUiState
    data class WaitingConfirm(
        val unikey: String,
        val qrUrl: String,
        val matrix: BitMatrix,
        val nickname: String,
        val avatarUrl: String
    ) : QrUiState

    data class Expired(val qrUrl: String, val matrix: BitMatrix?) : QrUiState
    data object Success : QrUiState
    data class Error(val message: String, val isRiskBlocked: Boolean = false) : QrUiState
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    var ncmCookie by rememberPreference(ncmCookieKey, "")
    var userId by rememberPreference(userIdKye, 0L)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = QR, 1 = WebView, 2 = Cookie

    val bottomContentPadding = LocalBottomContentPadding.current

    LaunchedEffect(Unit) {
        setStableDeviceId(getDeviceID())
    }

    val completeLogin: (Map<String, String>, Long, String?) -> Unit = { cookieMap, resolvedUserId, nickname ->
        ncmCookie = json.encodeToString(cookieMap)
        if (resolvedUserId > 0L) {
            userId = resolvedUserId
        }
        LibraryRefreshBus.notifyChanged()
        if (!nickname.isNullOrBlank()) {
            Toast.makeText(context, "欢迎回来，$nickname", Toast.LENGTH_SHORT).show()
        }
        if (!navController.popBackStack()) {
            navController.navigate(Screen.Home.route) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ),
                title = { Text(stringResource(R.string.login)) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (selectedTab == 1 && webView?.canGoBack() == true) {
                                webView?.goBack()
                            } else {
                                navController.navigateUp()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(top = padding.calculateTopPadding(), bottom = bottomContentPadding)
                .fillMaxSize()
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                    label = { Text(stringResource(R.string.qr_login), maxLines = 1) }
                )
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                    label = { Text(stringResource(R.string.web_login), maxLines = 1) }
                )
                SegmentedButton(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                    label = { Text("Cookie", maxLines = 1) }
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(180)) { dir * it / 5 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(150)) { -dir * it / 5 } + fadeOut(tween(140)))
                },
                modifier = Modifier.weight(1f),
                label = "loginTabContent"
            ) { tab ->
                when (tab) {
                    0 -> QrLoginContent(
                        onSwitchToWeb = { selectedTab = 1 },
                        onSwitchToCookie = { selectedTab = 2 },
                        onLoginSuccess = { cookieMap, resolvedUserId, nickname ->
                            completeLogin(cookieMap, resolvedUserId, nickname)
                        }
                    )

                    1 -> WebLoginContent(
                        onWebViewReady = { webView = it },
                        onLoginSuccess = { cookieMap, resolvedUserId, nickname ->
                            completeLogin(cookieMap, resolvedUserId, nickname)
                        }
                    )

                    else -> CookieLoginContent(
                        onLoginSuccess = { cookieMap, resolvedUserId, nickname ->
                            completeLogin(cookieMap, resolvedUserId, nickname)
                        }
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebLoginContent(
    onWebViewReady: (WebView) -> Unit,
    onLoginSuccess: (cookieMap: Map<String, String>, userId: Long, nickname: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadProgress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }
    var isCheckingCookie by remember { mutableStateOf(false) }
    var loginHandled by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var defaultMobileUa by remember { mutableStateOf<String?>(null) }

    val tryReadCookies: (String?, Boolean) -> Unit = { currentUrl, showEmptyHint ->
        if (!loginHandled && !isCheckingCookie) {
            val cookieManager = CookieManager.getInstance()
            val cookieMap = cookieManager.collectLoginCookies(currentUrl ?: "https://music.163.com")
            if (!cookieMap.containsKey(CookieKeys.MUSIC_U)) {
                if (showEmptyHint) {
                    Toast.makeText(
                        context,
                        "暂未检测到登录凭证，请先完成登录后再点一次",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                isCheckingCookie = true
                scope.launch {
                    val previousCookies = CookieProvider.getCookieMap().toMap()
                    cookieMap.addDeviceInfo()
                    CookieProvider.init(cookieMap)
                    val batch = AccountApi.accountInfo().getOrNull()
                    val verifiedUserId = batch?.let {
                        it.profile.userId.takeIf { uid -> uid > 0L } ?: it.account.id
                    } ?: 0L
                    if (verifiedUserId > 0L) {
                        loginHandled = true
                        isCheckingCookie = false
                        webViewRef?.clearCache(true)
                        onLoginSuccess(
                            cookieMap,
                            verifiedUserId,
                            batch?.profile?.nickname?.takeIf { it.isNotBlank() }
                        )
                    } else {
                        if (previousCookies.isNotEmpty()) {
                            CookieProvider.init(previousCookies)
                        } else {
                            CookieProvider.clear()
                        }
                        isCheckingCookie = false
                        if (showEmptyHint) {
                            Toast.makeText(
                                context,
                                "检测到 MUSIC_U 但验活失败，请确认登录成功后重试",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(desktopMode, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        val targetUrl = if (desktopMode) {
            "https://music.163.com/#/login"
        } else {
            "https://music.163.com/m/login"
        }
        view.settings.apply {
            if (desktopMode) {
                userAgentString = NeteaseClientConfig.PC_WEB_USER_AGENT
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
            } else {
                userAgentString = defaultMobileUa
                useWideViewPort = false
                loadWithOverviewMode = false
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
            }
        }
        if (view.url != targetUrl) {
            view.loadUrl(targetUrl)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !desktopMode,
                onClick = { desktopMode = false },
                label = { Text("手机版", maxLines = 1) }
            )
            FilterChip(
                selected = desktopMode,
                onClick = { desktopMode = true },
                label = { Text("官网桌面版", maxLines = 1) }
            )
            Spacer(Modifier.weight(1f))
            FilledTonalButton(
                enabled = !isCheckingCookie,
                onClick = { tryReadCookies(webViewRef?.url, true) }
            ) {
                Text(if (isCheckingCookie) "读取中…" else "我已登录，读取凭证", maxLines = 1)
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        defaultMobileUa = settings.userAgentString
                            ?.replace("; wv", "")
                            ?.replace("Version/4.0 ", "")
                            .orEmpty()
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = (newProgress / 100f).coerceIn(0f, 1f)
                                isLoading = newProgress < 100
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (url?.startsWith("https://y.music.163.com/m") == true ||
                                    url?.startsWith("https://music.163.com") == true
                                ) {
                                    tryReadCookies(url, false)
                                }
                            }
                        }
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            userAgentString = defaultMobileUa
                        }
                        webViewRef = this
                        onWebViewReady(this)
                    }
                }
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = isLoading,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                LinearProgressIndicator(
                    progress = { loadProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CookieLoginContent(
    onLoginSuccess: (cookieMap: Map<String, String>, userId: Long, nickname: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SnowflakeGlassSurface(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Cookie（MUSIC_U）登录",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "直接粘贴网页版登录后获得的 MUSIC_U 值或完整 Cookie 字符串，可绕开扫码风控拦截。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = inputText,
                    onValueChange = {
                        inputText = it
                        if (errorMessage != null) errorMessage = null
                    },
                    enabled = !isVerifying,
                    minLines = 4,
                    maxLines = 8,
                    placeholder = { Text("粘贴 MUSIC_U 值、MUSIC_U=... 或完整 Cookie 字符串") },
                    modifier = Modifier.fillMaxWidth()
                )

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        enabled = !isVerifying,
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clipText.isBlank()) {
                                Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                            } else {
                                inputText = clipText.trim()
                                errorMessage = null
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("从剪贴板粘贴")
                    }

                    Button(
                        enabled = !isVerifying && inputText.isNotBlank(),
                        onClick = {
                            val parsed = parseUserCookieInput(inputText)
                            if (parsed.isEmpty()) {
                                errorMessage = "未识别到有效的 MUSIC_U，请检查是否完整复制"
                                return@Button
                            }
                            isVerifying = true
                            errorMessage = null
                            scope.launch {
                                val previousCookies = CookieProvider.getCookieMap().toMap()
                                val candidate = parsed.toMutableMap().apply { addDeviceInfo() }
                                CookieProvider.init(candidate)

                                val accountResult = AccountApi.accountInfo()
                                val batch = accountResult.getOrNull()
                                val verifiedUserId = batch?.let {
                                    it.profile.userId.takeIf { uid -> uid > 0L } ?: it.account.id
                                } ?: 0L

                                if (verifiedUserId > 0L) {
                                    val nickname = batch?.profile?.nickname?.takeIf { it.isNotBlank() }
                                    isVerifying = false
                                    onLoginSuccess(candidate, verifiedUserId, nickname)
                                } else {
                                    // Restore prior login session on verification failure
                                    if (previousCookies.isNotEmpty()) {
                                        CookieProvider.init(previousCookies)
                                    } else {
                                        CookieProvider.clear()
                                    }
                                    isVerifying = false
                                    val reason = accountResult.exceptionOrNull()?.message
                                    errorMessage = if (!reason.isNullOrBlank()) {
                                        "验证失败：$reason"
                                    } else {
                                        "Cookie 已失效或未登录，请重新获取 MUSIC_U"
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (isVerifying) "验证中…" else "验证并登录")
                    }
                }
            }
        }

        SnowflakeGlassSurface(
            shape = RoundedCornerShape(20.dp),
            borderWidth = 0.75.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "获取 MUSIC_U 的 3 个步骤",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "1. 在浏览器打开 music.163.com 并登录账号。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "2. 按 F12 打开开发者工具，进入「应用 / Application → Cookies → https://music.163.com」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "3. 复制 MUSIC_U 的值（或整段 Cookie 请求头），粘贴到上方并点击「验证并登录」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun QrLoginContent(
    onSwitchToWeb: () -> Unit,
    onSwitchToCookie: () -> Unit,
    onLoginSuccess: (cookieMap: Map<String, String>, userId: Long, nickname: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var uiState by remember { mutableStateOf<QrUiState>(QrUiState.Loading) }
    var pendingSaveUrl by remember { mutableStateOf<String?>(null) }

    fun saveQr(url: String) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                QrCodeUtils.saveQrToGallery(context, url)
            }
            val message = result.getOrElse { "保存失败：${it.message ?: "未知错误"}" }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val url = pendingSaveUrl
        pendingSaveUrl = null
        if (granted && url != null) {
            saveQr(url)
        } else if (!granted) {
            Toast.makeText(context, "需要存储权限才能保存二维码", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(refreshTrigger) {
        val pcDeviceId = getOrCreatePcDeviceId()
        uiState = QrUiState.Loading
        val keyResult = AccountApi.qrKey()
        val unikey = keyResult.getOrNull()?.resolvedUnikey().orEmpty()
        if (unikey.isBlank()) {
            val errorMsg = keyResult.exceptionOrNull()?.message ?: "获取二维码失败，请检查网络"
            uiState = QrUiState.Error(errorMsg)
            return@LaunchedEffect
        }

        // Attach official PC chainId bound to the exact same 52-char uppercase hex pcDeviceId.
        val qrUrl = QrCodeUtils.buildQrLoginUrl(unikey = unikey, deviceId = pcDeviceId)
        val matrix = runCatching {
            withContext(Dispatchers.Default) { QrCodeUtils.encodeQrMatrix(qrUrl, size = 0) }
        }.getOrElse {
            uiState = QrUiState.Error("生成二维码失败：${it.message}")
            return@LaunchedEffect
        }

        uiState = QrUiState.WaitingScan(unikey = unikey, qrUrl = qrUrl, matrix = matrix)

        while (isActive) {
            delay(QR_POLL_INTERVAL_MS)
            val checkResult = AccountApi.qrCheck(unikey).getOrNull() ?: continue
            val code = checkResult.response.code
            when (code) {
                QrLoginStatus.WAITING_SCAN -> {
                    uiState = QrUiState.WaitingScan(unikey = unikey, qrUrl = qrUrl, matrix = matrix)
                }

                QrLoginStatus.WAITING_CONFIRM -> {
                    uiState = QrUiState.WaitingConfirm(
                        unikey = unikey,
                        qrUrl = qrUrl,
                        matrix = matrix,
                        nickname = checkResult.response.nickname.orEmpty(),
                        avatarUrl = checkResult.response.avatarUrl.orEmpty()
                    )
                }

                QrLoginStatus.EXPIRED -> {
                    uiState = QrUiState.Expired(qrUrl = qrUrl, matrix = matrix)
                    break
                }

                QrLoginStatus.AUTHORIZED -> {
                    val cookieMap = checkResult.cookieMap.toMutableMap()
                    if (!cookieMap.containsKey(CookieKeys.MUSIC_U)) {
                        uiState = QrUiState.Error("未获取到有效登录凭证（MUSIC_U），请改用 Cookie 登录")
                        break
                    }
                    cookieMap.addDeviceInfo()
                    CookieProvider.init(cookieMap)
                    uiState = QrUiState.Success

                    val batch = AccountApi.accountInfo().getOrNull()
                    val verifiedUserId = batch?.let {
                        it.profile.userId.takeIf { uid -> uid > 0L } ?: it.account.id
                    } ?: 0L
                    val nickname = batch?.profile?.nickname?.takeIf { it.isNotBlank() }
                    onLoginSuccess(cookieMap, verifiedUserId, nickname)
                    break
                }

                -462, 8821 -> {
                    uiState = QrUiState.Error(
                        message = "触发网易云登录风控拦截（code=$code）。请勿反复刷新二维码（以免触发 24 小时冷却），建议切换上方「网页登录」或「Cookie」登录。",
                        isRiskBlocked = true
                    )
                    break
                }

                else -> {
                    val detail = checkResult.response.message?.takeIf { it.isNotBlank() }
                    uiState = QrUiState.Error(
                        message = "登录状态异常（code=$code${if (detail != null) "：$detail" else ""}）。请勿反复刷新二维码，可改用「网页登录」或「Cookie」登录。",
                        isRiskBlocked = true
                    )
                    break
                }
            }
        }
    }

    val currentQrUrl = when (val state = uiState) {
        is QrUiState.WaitingScan -> state.qrUrl
        is QrUiState.WaitingConfirm -> state.qrUrl
        is QrUiState.Expired -> state.qrUrl
        else -> null
    }
    val currentMatrix = when (val state = uiState) {
        is QrUiState.WaitingScan -> state.matrix
        is QrUiState.WaitingConfirm -> state.matrix
        is QrUiState.Expired -> state.matrix
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(4.dp))

        Text(
            text = "Snowflake",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        val statusText = when (val state = uiState) {
            is QrUiState.Loading -> "正在生成安全登录二维码…"
            is QrUiState.WaitingScan -> stringResource(R.string.qr_waiting_scan)
            is QrUiState.WaitingConfirm -> stringResource(R.string.qr_waiting_confirm)
            is QrUiState.Expired -> stringResource(R.string.qr_expired)
            is QrUiState.Success -> stringResource(R.string.qr_success)
            is QrUiState.Error -> state.message
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium,
            color = if (uiState is QrUiState.Error || uiState is QrUiState.Expired) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center
        )

        if ((uiState as? QrUiState.Error)?.isRiskBlocked == true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onSwitchToWeb,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("去网页登录")
                }
                Button(
                    onClick = onSwitchToCookie,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("去 Cookie 登录")
                }
            }
        }

        if (uiState is QrUiState.WaitingConfirm) {
            val confirm = uiState as QrUiState.WaitingConfirm
            if (confirm.nickname.isNotBlank() || confirm.avatarUrl.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (confirm.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = confirm.avatarUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                            )
                        }
                        if (confirm.nickname.isNotBlank()) {
                            Text(
                                text = confirm.nickname,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // High-contrast white rounded QR card
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.White,
            tonalElevation = 2.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.size(256.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                when {
                    currentMatrix != null -> {
                        QrMatrixCanvas(
                            matrix = currentMatrix,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (uiState is QrUiState.Expired) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.88f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.qr_expired),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF1F1F1F),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Button(onClick = { refreshTrigger++ }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.qr_refresh))
                                    }
                                }
                            }
                        }
                    }

                    uiState is QrUiState.Loading || uiState is QrUiState.Success -> {
                        CircularProgressIndicator()
                    }

                    uiState is QrUiState.Error -> {
                        Button(onClick = { refreshTrigger++ }) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.qr_refresh))
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val url = currentQrUrl ?: return@Button
                    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        pendingSaveUrl = url
                        writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        saveQr(url)
                    }
                },
                enabled = currentQrUrl != null && uiState !is QrUiState.Expired,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.qr_save_to_gallery))
            }

            FilledTonalButton(
                onClick = {
                    val launched = QrCodeUtils.launchNeteaseCloudMusic(context)
                    if (!launched) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.qr_netease_not_installed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.qr_open_netease))
            }

            OutlinedButton(
                onClick = { refreshTrigger++ },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.qr_refresh))
            }
        }

        Text(
            text = "提示：单机操作可先点击「保存二维码到相册」，再打开网易云音乐 App 扫一扫选择相册图片；若遇风控拦截，请直接使用上方「网页登录」或「Cookie」。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Composable
private fun QrMatrixCanvas(
    matrix: BitMatrix,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val width = matrix.width
        val height = matrix.height
        val moduleSize = minOf(size.width / width, size.height / height)
        val offsetX = (size.width - moduleSize * width) / 2f
        val offsetY = (size.height - moduleSize * height) / 2f
        val corner = CornerRadius(moduleSize * 0.18f, moduleSize * 0.18f)
        val darkColor = Color(0xFF0E1726)

        for (y in 0 until height) {
            for (x in 0 until width) {
                if (matrix.get(x, y)) {
                    drawRoundRect(
                        color = darkColor,
                        topLeft = Offset(offsetX + x * moduleSize, offsetY + y * moduleSize),
                        size = Size(moduleSize + 0.35f, moduleSize + 0.35f),
                        cornerRadius = corner
                    )
                }
            }
        }
    }
}

private fun CookieManager.collectLoginCookies(currentUrl: String): MutableMap<String, String> {
    flush()
    val cookieUrls = linkedSetOf(
        "https://music.163.com",
        "https://y.music.163.com",
        "https://interface.music.163.com",
        currentUrl
    )
    return buildMap {
        cookieUrls.forEach { url ->
            getCookie(url)?.let { putAll(parseCookieString(it)) }
        }
    }.toMutableMap()
}

private fun MutableMap<String, String>.addDeviceInfo() {
    this[CookieKeys.DEVICE_ID] = getDeviceID()
    this[CookieKeys.OS_VER] = Build.VERSION.RELEASE
    this[CookieKeys.MOBILE_NAME] = Build.MODEL
}
