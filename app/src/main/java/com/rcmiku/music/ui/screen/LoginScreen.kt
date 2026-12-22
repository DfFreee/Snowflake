package com.rcmiku.music.ui.screen

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.QrCodeUtils
import com.rcmiku.music.utils.getDeviceID
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.model.QrLoginStatus
import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.json
import com.rcmiku.ncmapi.utils.parseCookieString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    data class Error(val message: String) : QrUiState
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    navController: NavController,
) {
    var ncmCookie by rememberPreference(ncmCookieKey, "")
    var userId by rememberPreference(userIdKye, 0L)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = QR (default), 1 = WebView

    val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current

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
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    label = { Text(stringResource(R.string.qr_login)) }
                )
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    label = { Text(stringResource(R.string.web_login)) }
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
            if (tab == 0) {
                QrLoginContent(
                    onLoginSuccess = { cookieMap, resolvedUserId ->
                        ncmCookie = json.encodeToString(cookieMap)
                        if (resolvedUserId > 0L) {
                            userId = resolvedUserId
                        }
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(
                                        view: WebView?,
                                        url: String?,
                                    ) {
                                        if (url?.startsWith("https://y.music.163.com/m") == true) {
                                            val cookieManager = CookieManager.getInstance()
                                            val cookieMap = cookieManager.collectLoginCookies(url)
                                            if (!cookieMap.containsKey(CookieKeys.MUSIC_U)) {
                                                Toast.makeText(
                                                    context,
                                                    "登录状态尚未生效，请完成登录后稍等片刻",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                return
                                            }
                                            cookieMap.addDeviceInfo()
                                            ncmCookie = json.encodeToString(cookieMap)
                                            CookieProvider.init(cookieMap)
                                            view?.clearCache(true)
                                            navController.navigate(Screen.Home.route)
                                        }
                                    }
                                }
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                }
                                webView = this
                                loadUrl("https://music.163.com/m/login")
                            }
                        }
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun QrLoginContent(
    onLoginSuccess: (cookieMap: Map<String, String>, userId: Long) -> Unit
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
        uiState = QrUiState.Loading
        val keyResult = AccountApi.qrKey()
        val unikey = keyResult.getOrNull()?.resolvedUnikey().orEmpty()
        if (unikey.isBlank()) {
            val errorMsg = keyResult.exceptionOrNull()?.message ?: "获取二维码失败，请检查网络"
            uiState = QrUiState.Error(errorMsg)
            return@LaunchedEffect
        }

        val qrUrl = QrCodeUtils.buildQrLoginUrl(unikey)
        val matrix = runCatching {
            withContext(Dispatchers.Default) { QrCodeUtils.encodeQrMatrix(qrUrl, size = 0) }
        }.getOrElse {
            uiState = QrUiState.Error("生成二维码失败：${it.message}")
            return@LaunchedEffect
        }

        uiState = QrUiState.WaitingScan(unikey = unikey, qrUrl = qrUrl, matrix = matrix)

        while (isActive) {
            delay(2000L)
            val checkResult = AccountApi.qrCheck(unikey).getOrNull() ?: continue
            when (checkResult.response.code) {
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
                        uiState = QrUiState.Error("未获取到有效登录凭证（MUSIC_U），请重试")
                        break
                    }
                    cookieMap.addDeviceInfo()
                    CookieProvider.init(cookieMap)
                    uiState = QrUiState.Success

                    val verifiedUserId = AccountApi.accountInfo().getOrNull()?.let { batch ->
                        batch.profile.userId.takeIf { it > 0L } ?: batch.account.id
                    } ?: 0L
                    onLoginSuccess(cookieMap, verifiedUserId)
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
            text = "提示：单机操作可先点击「保存二维码到相册」，再打开网易云音乐 App 扫一扫选择相册图片。",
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
