# AUTOMATION_BACKLOG

Thứ tự ưu tiên: **Sửa bug → Viết test → Refactor → Bảo mật → Hiệu năng → Tài liệu**.
Quy ước: `- [ ]` chưa làm | `- [x]` xong (kèm nhánh/PR).

## 1. Sửa bug
- [ ] `app/src/main/java/com/splitmate/tiktokadguard/vpn/TikTokDnsVpnService.kt`: Thêm xử lý DNS qua TCP (hoặc fallback khi gói UDP > 512 byte bị truncate TC=1) để không rớt truy vấn DNS lớn.
- [ ] `app/src/main/java/com/splitmate/tiktokadguard/browser/GeckoBrowserHolder.kt`: Hỗ trợ `GeckoSession.ContentDelegate` mở link ngoài / fullscreen video YouTube đúng chuẩn trên điện thoại.

## 2. Viết test
- [ ] Thêm JUnit unit test cho `DnsPacketCodec.kt` (`parseIpv4UdpDns`, `buildNxDomainDnsResponse`, `buildIpv4UdpResponsePacket` kiểm tra checksum IPv4/UDP).
- [ ] Thêm JUnit unit test cho `BlocklistRepository.kt` (so khớp exact domain, subdomain `*.doubleclick.net`, custom domain, bật/tắt từng nhóm).

## 3. Refactor
- [ ] Nạp danh sách filter chuẩn dạng asset (AdGuard DNS / Vietnam hosts list) vào `BlocklistRepository.kt` bằng `HashSet` để chặn thêm mạng quảng cáo Việt Nam (DEBET, SUNWIN, banner truyện/phim) thay vì danh sách tĩnh ít dòng.
- [ ] Tạo `app/src/main/java/com/splitmate/tiktokadguard/vpn/VpnBootTileService.kt` (`TileService` Quick Settings trên thanh thông báo Android) để bật/tắt nhanh bộ lọc DNS.

## 4. Bảo mật
- [ ] Kiểm tra `TikTokDnsVpnService.kt` đảm bảo không rò rỉ DNS IPv6 khi thiết bị dùng mạng 5G/Wi-Fi IPv6 (chặn/route thêm DNS IPv6 cục bộ hoặc cấu hình `addDnsServer` phù hợp).

## 5. Hiệu năng
- [ ] `BlocklistRepository.kt`: Tối ưu `matchesAny` bằng duyệt ngược suffix theo từng dấu `.` (`O(labels)`) thay vì duyệt tuyến tính `O(rules)` khi danh sách lên vài chục nghìn domain.

## 6. Tài liệu
- [ ] Cập nhật `README.md`: Bổ sung hướng dẫn tắt Secure DNS (DoH) trên Chrome để chặn quảng cáo web qua DNS VPN, và hướng dẫn dùng tab `YouTube & Web` với uBlock Origin.
