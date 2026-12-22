package com.rcmiku.ncmapi.utils

object NeteaseClientConfig {
    const val APP_VERSION = "9.4.32.251222163637"
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; Mi A3 Build/QQ3A.200705.002; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
            "Chrome/143.0.7499.34 Mobile Safari/537.36 NeteaseMusic/$APP_VERSION"

    const val EAPI_PC_DOMAIN = "https://interfacepc.music.163.com"
    const val PC_APP_VERSION = "3.1.29.205117"
    const val PC_OS_VERSION = "Microsoft-Windows-10-Professional-build-19045-64bit"
    const val PC_CHANNEL = "netease"
    const val PC_VERSION_CODE = "140"
    const val PC_RESOLUTION = "1920x1080"

    const val PC_DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Safari/537.36 Chrome/91.0.4472.164 NeteaseMusicDesktop/$PC_APP_VERSION"

    const val PC_WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    val cookieOverrides = mapOf(
        CookieKeys.OS to "android",
        CookieKeys.APP_VER to APP_VERSION,
        CookieKeys.CHANNEL to "xiaomi",
        CookieKeys.VERSION_CODE to "6006066",
        CookieKeys.RESOLUTION to "2268x1080"
    )

    val pcQrCookieOverrides = mapOf(
        CookieKeys.OS to "pc",
        CookieKeys.APP_VER to PC_APP_VERSION,
        CookieKeys.OS_VER to PC_OS_VERSION,
        CookieKeys.CHANNEL to PC_CHANNEL,
        CookieKeys.VERSION_CODE to PC_VERSION_CODE,
        CookieKeys.RESOLUTION to PC_RESOLUTION,
        CookieKeys.MOBILE_NAME to ""
    )
}
