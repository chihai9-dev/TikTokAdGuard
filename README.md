# TikTok AdGuard (Android Local DNS VPN)

Ứng dụng Android (Kotlin + Jetpack Compose + `VpnService`) chặn domain quảng cáo, Pangle SDK và telemetry của TikTok ngay trên thiết bị **không cần root**.

## Cơ chế hoạt động

1. App tạo một VPN cục bộ (`10.8.0.2/32`) và chỉ định tuyến duy nhất IP DNS ảo (`10.8.0.1/32`) đi qua TUN interface (`TikTokDnsVpnService`). Toàn bộ traffic video/CDN khác đi thẳng qua mạng bình thường, không bị nghẽn băng thông.
2. `DnsPacketCodec` giải mã gói IPv4 + UDP + DNS (port 53):
   - Nếu domain khớp danh sách chặn (`BlocklistRepository`), service trả về **NXDOMAIN** ngay lập tức và ghi log real-time (`VpnState`).
   - Nếu domain hợp lệ, service forward truy vấn qua `DatagramSocket` đã `protect()` tới Upstream DNS (`1.1.1.1` hoặc `8.8.8.8`) rồi trả kết quả về TUN.

## Giới hạn kỹ thuật thực tế

- **Chặn được**: Domain quảng cáo (`ads*.tiktok.com`, `pangle.io`, `pangolin-sdk-toutiao.com`, `ad.toutiao.com`) và telemetry/tracking (`analytics*.tiktok.com`, `log*.tiktokv.com`, `mon*.tiktokv.com`).
- **Không chặn được ở tầng DNS**: Video tài trợ (In-Feed Sponsored Ads) được trả chung trong feed API và CDN chính của TikTok (`api*.tiktokv.com`, `v16*.tiktokcdn.com`). Để lọc sâu hơn cần giải mã HTTPS (MITM CA) hoặc hook trực tiếp vào app.

## Cách build & chạy

1. Mở thư mục `TikTokAdGuard` bằng **Android Studio** (Ladybug / Meerkat trở lên, JDK 17+, Android SDK 35).
2. Sync Gradle và chạy trên máy thật hoặc Emulator (`minSdk 26`).
3. Bấm **Bật bảo vệ TikTok** và chấp nhận hộp thoại cấp quyền VPN của hệ thống.
