package com.splitmate.tiktokadguard.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.splitmate.tiktokadguard.MainActivity
import com.splitmate.tiktokadguard.data.BlocklistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class TikTokDnsVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.splitmate.tiktokadguard.START"
        const val ACTION_STOP = "com.splitmate.tiktokadguard.STOP"
        private const val CHANNEL_ID = "tiktok_adguard_vpn"
        private const val NOTIFICATION_ID = 1001
        private const val VIRTUAL_DNS_IP = "10.8.0.1"
        private const val TUN_ADDRESS = "10.8.0.2"
        private const val MAX_PACKET_SIZE = 32767
        private const val DNS_TIMEOUT_MS = 3500
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var serviceScope: CoroutineScope? = null
    private val writeLock = Any()

    override fun onCreate() {
        super.onCreate()
        BlocklistRepository.init(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }

        if (vpnInterface == null) {
            startVpn()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun startVpn() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val builder = Builder()
            .setSession("TikTok AdGuard")
            .setMtu(1500)
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(VIRTUAL_DNS_IP)
            .addRoute(VIRTUAL_DNS_IP, 32)

        // Exclude our own app so upstream DNS sockets never loop
        runCatching { builder.addDisallowedApplication(packageName) }

        vpnInterface = builder.establish()
        if (vpnInterface == null) {
            stopSelf()
            return
        }

        VpnState.setRunning(true)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serviceScope = scope

        scope.launch {
            runPacketLoop(vpnInterface!!)
        }
    }

    private fun runPacketLoop(tunFd: ParcelFileDescriptor) {
        val input = FileInputStream(tunFd.fileDescriptor)
        val output = FileOutputStream(tunFd.fileDescriptor)
        val buffer = ByteArray(MAX_PACKET_SIZE)

        while (serviceScope?.isActive == true) {
            val length = try {
                input.read(buffer)
            } catch (_: Exception) {
                break
            }

            if (length <= 0) continue

            val parsed = DnsPacketCodec.parseIpv4UdpDns(buffer, length) ?: continue

            if (BlocklistRepository.shouldBlock(parsed.queryDomain)) {
                VpnState.recordBlocked(parsed.queryDomain)
                val nxDns = DnsPacketCodec.buildNxDomainDnsResponse(parsed.dnsPayload)
                val respPacket = DnsPacketCodec.buildIpv4UdpResponsePacket(parsed, nxDns)
                writeToTun(output, respPacket)
            } else {
                VpnState.recordAllowed()
                serviceScope?.launch {
                    val upstreamResp = forwardDnsQuery(parsed.dnsPayload)
                    if (upstreamResp != null) {
                        val respPacket = DnsPacketCodec.buildIpv4UdpResponsePacket(parsed, upstreamResp)
                        writeToTun(output, respPacket)
                    }
                }
            }
        }
    }

    private fun forwardDnsQuery(dnsQuery: ByteArray): ByteArray? {
        val upstreamIp = BlocklistRepository.upstreamDns.value
        return try {
            DatagramSocket().use { socket ->
                protect(socket)
                socket.soTimeout = DNS_TIMEOUT_MS
                val address = InetAddress.getByName(upstreamIp)
                val requestPacket = DatagramPacket(dnsQuery, dnsQuery.size, address, 53)
                socket.send(requestPacket)

                val respBuf = ByteArray(4096)
                val respPacket = DatagramPacket(respBuf, respBuf.size)
                socket.receive(respPacket)
                respBuf.copyOf(respPacket.length)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeToTun(output: FileOutputStream, packet: ByteArray) {
        synchronized(writeLock) {
            runCatching {
                output.write(packet)
            }
        }
    }

    private fun stopVpn() {
        VpnState.setRunning(false)
        serviceScope?.cancel()
        serviceScope = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TikTok AdGuard VPN",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Chạy bộ lọc DNS cục bộ chặn quảng cáo & tracking TikTok"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("TikTok AdGuard đang bật")
            .setContentText("Đang lọc DNS cục bộ cho quảng cáo & tracking TikTok")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }
}
