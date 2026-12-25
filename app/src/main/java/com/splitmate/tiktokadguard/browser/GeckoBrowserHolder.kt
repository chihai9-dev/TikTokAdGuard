package com.splitmate.tiktokadguard.browser

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession

object GeckoBrowserHolder {
    private var runtime: GeckoRuntime? = null
    private var session: GeckoSession? = null

    private val _currentUrl = MutableStateFlow("https://m.youtube.com")
    val currentUrl: StateFlow<String> = _currentUrl.asStateFlow()

    private val _ublockStatus = MutableStateFlow("Đang khởi tạo uBlock Origin...")
    val ublockStatus: StateFlow<String> = _ublockStatus.asStateFlow()

    fun getOrCreateSession(context: Context): GeckoSession {
        val appContext = context.applicationContext
        val activeRuntime = runtime ?: GeckoRuntime.create(appContext).also { rt ->
            runtime = rt
            rt.webExtensionController
                .ensureBuiltIn("resource://android/assets/ublock/", "uBlock0@raymondhill.net")
                .accept(
                    { _ublockStatus.value = "uBlock Origin: Đã kích hoạt" },
                    { err ->
                        _ublockStatus.value =
                            "uBlock Origin lỗi: ${err?.message ?: "không xác định"}"
                    }
                )
        }

        return session ?: GeckoSession().also { s ->
            s.progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    _currentUrl.value = url
                }
            }
            s.open(activeRuntime)
            s.loadUri(_currentUrl.value)
            session = s
        }
    }

    fun loadInput(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        val url = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
        _currentUrl.value = url
        session?.loadUri(url)
    }

    fun goBack() {
        session?.goBack()
    }

    fun reload() {
        session?.reload()
    }
}
