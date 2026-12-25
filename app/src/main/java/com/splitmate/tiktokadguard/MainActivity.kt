package com.splitmate.tiktokadguard

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.splitmate.tiktokadguard.data.BlocklistRepository
import com.splitmate.tiktokadguard.vpn.TikTokDnsVpnService
import com.splitmate.tiktokadguard.vpn.VpnState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BlocklistRepository.init(applicationContext)

        setContent {
            MaterialTheme {
                TikTokAdGuardScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TikTokAdGuardScreen() {
    val context = LocalContext.current
    val isRunning by VpnState.isRunning.collectAsState()
    val blockedCount by VpnState.blockedCount.collectAsState()
    val allowedCount by VpnState.allowedCount.collectAsState()
    val recentBlocked by VpnState.recentBlocked.collectAsState()

    val blockAds by BlocklistRepository.blockAds.collectAsState()
    val blockAnalytics by BlocklistRepository.blockAnalytics.collectAsState()
    val customDomains by BlocklistRepository.customDomains.collectAsState()
    val upstreamDns by BlocklistRepository.upstreamDns.collectAsState()

    var newDomainText by remember { mutableStateOf("") }

    fun startVpnService() {
        val intent = Intent(context, TikTokDnsVpnService::class.java).apply {
            action = TikTokDnsVpnService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopVpnService() {
        val intent = Intent(context, TikTokDnsVpnService::class.java).apply {
            action = TikTokDnsVpnService.ACTION_STOP
        }
        context.startService(intent)
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startVpnService()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            startVpnService()
        }
    }

    fun onToggleVpn() {
        if (isRunning) {
            stopVpnService()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            startVpnService()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TikTok AdGuard", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isRunning) Color(0xFFECFDF5) else Color(0xFFF1F5F9)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (isRunning) Color(0xFF059669) else Color(0xFF64748B)
                            )
                            Column {
                                Text(
                                    text = if (isRunning) "Bộ lọc DNS đang bật" else "Bộ lọc DNS đang tắt",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Local VPN không root · Chỉ lọc truy vấn DNS (10.8.0.1)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatBox(
                                label = "Đã chặn",
                                value = blockedCount.toString(),
                                color = Color(0xFFDC2626),
                                modifier = Modifier.weight(1f)
                            )
                            StatBox(
                                label = "Cho phép",
                                value = allowedCount.toString(),
                                color = Color(0xFF2563EB),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onToggleVpn() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) Color(0xFFDC2626) else Color(0xFF2563EB)
                                )
                            ) {
                                Text(if (isRunning) "Tắt bảo vệ" else "Bật bảo vệ TikTok")
                            }
                            OutlinedButton(onClick = { VpnState.resetStats() }) {
                                Text("Đặt lại")
                            }
                        }
                    }
                }
            }

            item {
                Card {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Bộ lọc & DNS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        ToggleRow(
                            title = "Chặn domain Quảng cáo & Pangle SDK",
                            checked = blockAds,
                            onCheckedChange = { BlocklistRepository.setBlockAds(context, it) }
                        )
                        ToggleRow(
                            title = "Chặn Telemetry & Analytics TikTok",
                            checked = blockAnalytics,
                            onCheckedChange = { BlocklistRepository.setBlockAnalytics(context, it) }
                        )
                        Text(
                            text = "Upstream DNS",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF475569)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("1.1.1.1" to "Cloudflare", "8.8.8.8" to "Google").forEach { (ip, label) ->
                                FilterChip(
                                    selected = upstreamDns == ip,
                                    onClick = { BlocklistRepository.setUpstreamDns(context, ip) },
                                    label = { Text("$label ($ip)") }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Chặn domain tùy chỉnh",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newDomainText,
                                onValueChange = { newDomainText = it },
                                placeholder = { Text("vd: ads.example.com") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    BlocklistRepository.addCustomDomain(context, newDomainText)
                                    newDomainText = ""
                                }
                            ) {
                                Text("Thêm")
                            }
                        }
                        if (customDomains.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                customDomains.sorted().forEach { domain ->
                                    AssistChip(
                                        onClick = { BlocklistRepository.removeCustomDomain(context, domain) },
                                        label = { Text(domain) },
                                        trailingIcon = {
                                            Icon(Icons.Default.Close, contentDescription = "Xóa")
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))
                ) {
                    Text(
                        text = "Lưu ý kỹ thuật: Bộ lọc hoạt động ở tầng DNS qua VpnService cục bộ (không cần root, không làm chậm luồng video). Các domain quảng cáo/Pangle/tracking bị chặn trực tiếp; tuy nhiên video tài trợ (In-Feed Sponsored) dùng chung CDN/API feed chính với video thường sẽ không thể tách riêng chỉ bằng DNS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF92400E),
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            item {
                Text(
                    text = "Nhật ký chặn gần đây (${recentBlocked.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (recentBlocked.isEmpty()) {
                item {
                    Text(
                        text = "Chưa có domain nào bị chặn trong phiên này.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B)
                    )
                }
            } else {
                items(recentBlocked) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(entry.domain, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            entry.timestamp,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
