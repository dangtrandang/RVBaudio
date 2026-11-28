# RVBaudio – MVP & Verification Checklist

Dùng checklist này để nghiệm thu từng mốc trước khi chuyển sang giai đoạn tiếp theo.

---

## Mốc 1: MVP 1 – Offline Library & Reader (Sau GĐ 0 + GĐ 1)

### Phạm vi dữ liệu & nền tảng (GĐ 0)
- [ ] App build & khởi chạy ổn định trên Android 8.0+ (single-module, Manual DI `AppContainer`, không Hilt/Koin).
- [ ] Room Database chỉ chứa đúng 5 bảng lõi: `novels`, `chapters`, `chapter_versions`, `reading_progress`, `background_tasks` (chưa tạo bảng Memory, SiteProfile, SpeechScript, AudioSegment).
- [ ] Ghi file `TextBlock[]` tuân thủ quy trình an toàn 4 bước (`.tmp` → xác minh `contentHash` → đổi tên nguyên tử → cập nhật Room) và không để sót file `.tmp`.

### Chức năng (GĐ 1)
- [ ] Thêm, sửa, xóa truyện thủ công (tên, tác giả, mô tả, ảnh bìa local).
- [ ] Home hiển thị truyện đang đọc và truyện đã thêm; Library có tìm kiếm, sắp xếp và lọc/đổi trạng thái đọc.
- [ ] Chi tiết truyện + danh sách chương; import file `.txt` (hoặc dán text) tách nhiều chương hoặc tạo chương đơn thành `ChapterVersion (ORIGINAL, status = READY)`.
- [ ] Reader hiển thị `TextBlock[]` mượt mà, chuyển chương Trước / Sau, thao tác chạm giữa ẩn/hiện thanh công cụ và chọn chương nhanh.
- [ ] Đổi font, cỡ chữ, giãn dòng, màu nền (Sáng / Tối / Sepia) áp dụng ngay lập tức.

### Kiểm thử nghiệm thu
- [ ] **Bền vững vị trí đọc:** Đọc đến giữa chương 3, force-close app, mở lại bấm "Đọc tiếp" → mở đúng `lastChapterId`, `lastVersionId`, `lastBlockId` và vị trí cuộn.
- [ ] **Fallback vị trí an toàn:** Khi `lastBlockId` không tồn tại hoặc chuyển phiên bản → không crash, không nhảy về đầu truyện mà khôi phục về block tương ứng hoặc `lastBlockOrdinal` gần nhất.
- [ ] **Phát hiện file thiếu/hỏng:** Xóa/làm hỏng thử 1 file JSON chương trong `filesDir` → Reader báo lỗi rõ ràng, không crash.
- [ ] **Bộ nhớ & chương dài:** Mở chương >10.000 từ cuộn mượt, chỉ nạp chương hiện tại vào RAM (không nạp toàn bộ truyện).
- [ ] **Bền vững offline:** Tắt mở app nhiều lần ở chế độ máy bay → không mất truyện, chương hay tiến độ.

---

## Mốc 2: MVP 2 – Web Import & Source Management (Sau GĐ 2)

### Chức năng
- [ ] Nhập URL (trang truyện hoặc trang chương) và duyệt trên Browser tích hợp đều tạo `PageSnapshot` đi qua chung `ImportCoordinator` → `ExtractionEngine`.
- [ ] Lưu & tái sử dụng `SiteProfile` theo `domain`; có `ReadabilityFallback` khi chưa có profile.
- [ ] Tải 1 chương, tải theo khoảng, tải toàn bộ với Pause / Resume / Cancel qua Foreground Service.
- [ ] Cập nhật danh sách chương & kiểm tra chương mới định kỳ (WorkManager 12h/24h).

### Kiểm thử nghiệm thu
- [ ] **Phục hồi Task Queue:** Tải 30 chương, kill app khi đang ở `RUNNING` (chương 10/30) → mở lại app không bị kẹt `RUNNING`, chuyển về `QUEUED`/`PAUSED` đúng tiến độ 10/30 và chạy tiếp idempotent từ chương 11.
- [ ] **Đọc offline sau tải:** Bật chế độ máy bay sau khi tải xong → đọc bình thường.
- [ ] **Bảo vệ SiteProfile:** Khi site trả lỗi HTML, không tự ghi đè profile cũ mà tăng `consecutiveFailures` và đánh dấu `NEEDS_REVIEW`.

---

## Mốc 3: AI Translation (Sau GĐ 3)

- [ ] Cấu hình 1 bộ AI mặc định duy nhất toàn app (Provider, Base URL, API Key, Model) + bấm Test API thành công.
- [ ] Dịch 1 chương và dịch hàng loạt theo khoảng qua `background_tasks`.
- [ ] `ORIGINAL` bất biến; dịch lại tạo `ChapterVersion (TRANSLATION, revision + 1)` mới và chỉ chuyển `isCurrent = true` khi `status = READY` (lỗi mạng không làm mất bản dịch cũ).
- [ ] Chuyển Bản gốc ↔ Bản dịch giữ nguyên vị trí đọc tương ứng.
- [ ] Sửa/tách/gộp/xóa `TextBlock` tạo `ChapterVersion (EDITED, createdFromVersionId = ...)` theo đúng quy tắc ổn định `blockId`.
- [ ] `LlmSiteAnalyzer` tạo được `SiteProfile` mới qua bước Validate → Test → Save.

---

## Mốc 4: Novel Memory (Sau GĐ 4)

- [ ] Phân tích ~10 chương đầu tạo bản mẫu nhân vật, bí danh, quan hệ, sự kiện, thuật ngữ kèm `sourceChapterId`, `firstSeenChapterOrder`, `confidenceStatus`, `evidenceSnippet`.
- [ ] Cập nhật Memory khi đọc chương mới mà không ghi đè dữ kiện người dùng đã `CONFIRMED`.
- [ ] **Kiểm thử chống spoiler:** Khi ở chương 10, truy vấn ngữ cảnh tuyệt đối không trả về dữ kiện có `firstSeenChapterOrder > 10`.
- [ ] Sửa xưng hô / thuật ngữ trong Memory → dịch chương kế tiếp áp dụng đúng quy ước mới.

---

## Mốc 5: Speech Script & Audiobook (Sau GĐ 5 + GĐ 6)

- [ ] Tách bạch 3 cấp `SpeechScript → SpeechSegment → AudioSegment` (1 `SpeechSegment` hỗ trợ nhiều `AudioSegment` phân biệt bằng `renderConfigHash`).
- [ ] **Kiểm thử Stale cục bộ:** Sửa 1 câu dịch trong đoạn B12 → chỉ các `SpeechSegment` của B12 chuyển sang `STALE`; toàn bộ đoạn khác giữ nguyên audio cũ.
- [ ] Cả Local TTS (`synthesizeToFile`) và API TTS cùng xuất file và phát qua chung Media3 (`ExoPlayer` + `MediaSessionService`).
- [ ] Phát nền khi tắt màn hình + điều khiển Pause / Resume / Next / Previous từ tai nghe Bluetooth & Notification.
- [ ] Reader tự highlight và cuộn chính xác theo `sourceBlockId` đang phát.
- [ ] Phát liên tục qua chương kế tiếp (tự chuẩn bị dịch/script/audio ở nền nếu cần).
- [ ] Audio Cache Manager dọn file cũ theo LRU mà không xóa file đang phát hoặc file ghim offline (`isPinned = true`).
- [ ] Xuất được file audiobook nghe độc lập.

---

## Mốc 6: Hoàn thiện & Ổn định (Sau GĐ 7)

- [ ] Backup ra ZIP + JSON → xóa sạch dữ liệu app → Restore lại nguyên vẹn truyện, tiến độ, bản dịch, Memory (không trùng/lệch ID nhờ UUID, không lộ API Key mặc định).
- [ ] Stress test với truyện 1.000+ chương: mở danh sách chương <300ms, cuộn mượt, không ANR.
- [ ] Phát audiobook nền liên tục >1 giờ ổn định, không rò rỉ bộ nhớ.
