package com.splitmate.tiktokadguard.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object BlocklistRepository {
    private const val PREFS_NAME = "tiktok_adguard_prefs"
    private const val KEY_CUSTOM_DOMAINS = "custom_domains"
    private const val KEY_BLOCK_ADS = "block_ads"
    private const val KEY_BLOCK_ANALYTICS = "block_analytics"
    private const val KEY_BLOCK_WEB_ADS = "block_web_ads"
    private const val KEY_UPSTREAM_DNS = "upstream_dns"

    private val tiktokAdDomains = setOf(
        "ads.tiktok.com",
        "ads-sg.tiktok.com",
        "ads-us.tiktok.com",
        "ads-api.tiktok.com",
        "business-api.tiktok.com",
        "pangle.io",
        "pangolin-sdk-toutiao.com",
        "pangolin-sdk-toutiao-b.com",
        "pangolin16.sgsnssdk.com",
        "ad.toutiao.com",
        "sf16-static.i18n-pglstatp.com",
        "lf16-pkgcdn.pitaya-clientai.com"
    )

    private val tiktokAnalyticsDomains = setOf(
        "analytics.tiktok.com",
        "analytics-sg.tiktok.com",
        "log.tiktokv.com",
        "log-va.tiktokv.com",
        "log16-normal-useast1a.tiktokv.com",
        "mon.tiktokv.com",
        "mon-sg.tiktokv.com",
        "mon.isnssdk.com",
        "abtest-sg-tiktok.byteoversea.com",
        "gurd.snssdk.com",
        "xlog.tiktokv.com"
    )

    private val webAdDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "adnxs.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "propellerads.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitabledisplaynetwork.com",
        "trafficjunky.net",
        "juicyads.com",
        "yllix.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "adsafeprotected.com",
        "moatads.com"
    )

    @Volatile
    private var bundledWebDomains: Set<String> = emptySet()

    @Volatile
    private var initialized = false

    private val _blockAds = MutableStateFlow(true)
    val blockAds: StateFlow<Boolean> = _blockAds.asStateFlow()

    private val _blockAnalytics = MutableStateFlow(true)
    val blockAnalytics: StateFlow<Boolean> = _blockAnalytics.asStateFlow()

    private val _blockWebAds = MutableStateFlow(true)
    val blockWebAds: StateFlow<Boolean> = _blockWebAds.asStateFlow()

    private val _customDomains = MutableStateFlow<Set<String>>(emptySet())
    val customDomains: StateFlow<Set<String>> = _customDomains.asStateFlow()

    private val _upstreamDns = MutableStateFlow("1.1.1.1")
    val upstreamDns: StateFlow<String> = _upstreamDns.asStateFlow()

    fun init(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _blockAds.value = prefs.getBoolean(KEY_BLOCK_ADS, true)
        _blockAnalytics.value = prefs.getBoolean(KEY_BLOCK_ANALYTICS, true)
        _blockWebAds.value = prefs.getBoolean(KEY_BLOCK_WEB_ADS, true)
        _customDomains.value = prefs.getStringSet(KEY_CUSTOM_DOMAINS, emptySet()) ?: emptySet()
        _upstreamDns.value = prefs.getString(KEY_UPSTREAM_DNS, "1.1.1.1") ?: "1.1.1.1"

        if (!initialized) {
            initialized = true
            CoroutineScope(Dispatchers.IO).launch {
                bundledWebDomains = loadBundledBlocklist(appContext)
            }
        }
    }

    private fun loadBundledBlocklist(context: Context): Set<String> {
        return runCatching {
            val loaded = HashSet<String>(32768)
            context.assets.open("hosts_blocklist.txt").bufferedReader().useLines { lines ->
                lines.forEach { raw ->
                    val line = raw.trim().lowercase()
                    if (line.isNotEmpty() && !line.startsWith("#") && line.contains(".")) {
                        loaded.add(line)
                    }
                }
            }
            loaded
        }.getOrDefault(emptySet())
    }

    fun setBlockAds(context: Context, enabled: Boolean) {
        _blockAds.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BLOCK_ADS, enabled)
            .apply()
    }

    fun setBlockAnalytics(context: Context, enabled: Boolean) {
        _blockAnalytics.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BLOCK_ANALYTICS, enabled)
            .apply()
    }

    fun setBlockWebAds(context: Context, enabled: Boolean) {
        _blockWebAds.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BLOCK_WEB_ADS, enabled)
            .apply()
    }

    fun setUpstreamDns(context: Context, dnsIp: String) {
        _upstreamDns.value = dnsIp
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UPSTREAM_DNS, dnsIp)
            .apply()
    }

    fun addCustomDomain(context: Context, rawDomain: String) {
        val clean = rawDomain.trim().lowercase().removePrefix("*.")
        if (clean.isBlank() || !clean.contains(".")) return
        val next = _customDomains.value + clean
        _customDomains.value = next
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_CUSTOM_DOMAINS, next)
            .apply()
    }

    fun removeCustomDomain(context: Context, domain: String) {
        val next = _customDomains.value - domain
        _customDomains.value = next
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_CUSTOM_DOMAINS, next)
            .apply()
    }

    fun shouldBlock(domain: String): Boolean {
        val normalized = domain.trim().lowercase().trimEnd('.')
        if (normalized.isEmpty()) return false

        if (_blockAds.value && matchesAny(normalized, tiktokAdDomains)) {
            return true
        }
        if (_blockAnalytics.value && matchesAny(normalized, tiktokAnalyticsDomains)) {
            return true
        }
        if (_blockWebAds.value) {
            if (matchesAny(normalized, webAdDomains) || matchesAny(normalized, bundledWebDomains)) {
                return true
            }
        }
        if (matchesAny(normalized, _customDomains.value)) {
            return true
        }
        return false
    }

    private fun matchesAny(domain: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        if (domain in set) return true
        var idx = domain.indexOf('.')
        while (idx != -1 && idx + 1 < domain.length) {
            val parent = domain.substring(idx + 1)
            if (parent in set) return true
            idx = domain.indexOf('.', idx + 1)
        }
        return false
    }
}
