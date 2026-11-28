# RVBaudio – Product Scope

> **Định vị:** Ứng dụng Android đọc truyện hoàn chỉnh (Local-first), có AI hỗ trợ dịch thuật, duy trì trí nhớ xuyên suốt bộ truyện (Novel Memory) và chuyển truyện thành audiobook có cảm xúc. Không phải AI chatbot gắn thêm trình đọc truyện.

---

## 1. Bốn miền chức năng cốt lõi

| Miền | Trách nhiệm |
| :--- | :--- |
| **Reading** | Thư viện, nhập truyện thủ công/web, quản lý chương, trình đọc (Reader), tiến độ đọc |
| **AI Translation** | 1 cấu hình AI mặc định toàn app, dịch chương/hàng loạt, bản gốc bất biến, sửa bản dịch |
| **Novel Memory** | Bộ nhớ dài hạn theo truyện (nhân vật, bí danh, quan hệ, sự kiện, thuật ngữ), chống spoiler |
| **Audiobook** | Speech Script (lời dẫn/hội thoại/cảm xúc), Local & API TTS, Media3 phát nền + Bluetooth + highlight |

---

## 2. Phân tầng MVP & Lộ trình phạm vi

### MVP 1 – Offline Library & Reader (GĐ 0 + GĐ 1)
Mục tiêu: Chứng minh app hoạt động như một trình đọc truyện offline ổn định, không mất dữ liệu.
- [ ] Quản lý thư viện truyện (thêm truyện thủ công, sửa metadata, tìm kiếm, sắp xếp, trạng thái đọc).
- [ ] Nhập nội dung chương từ file TXT hoặc dán text trực tiếp.
- [ ] Danh sách chương, tiến độ đọc, nút tiếp tục đọc nhanh.
- [ ] Reader: cuộn mượt, chuyển chương, lưu chính xác vị trí đọc (theo đoạn/vị trí cuộn).
- [ ] Tùy chỉnh giao diện đọc cơ bản (font, cỡ chữ, giãn dòng, màu nền sáng/tối/sepia).
- [ ] Lưu trữ hoàn toàn local (Room + File Storage), tắt mở app không mất dữ liệu.

### MVP 2 – Web Import & Source Management (GĐ 2)
Mục tiêu: Chứng minh khả năng lấy truyện từ website qua một luồng thống nhất.
- [ ] Nhập truyện từ URL (trang thông tin hoặc URL đang trong chương).
- [ ] Browser tích hợp (vừa duyệt web thêm truyện, vừa dự phòng cho trang JS/đăng nhập/Cloudflare).
- [ ] Site Profile dùng chung theo domain (Local trước → Fallback Readability → LLM phân tích khi cần, có bước kiểm tra trước khi lưu).
- [ ] Tải chương đơn lẻ, theo khoảng, toàn bộ; tạm dừng / tiếp tục / hủy.
- [ ] Cập nhật danh sách chương & kiểm tra chương mới định kỳ (12h/24h).

### Giai đoạn Mở rộng Core AI & Audio (GĐ 3 → GĐ 6)
- **GĐ 3 – AI Translation:** AI Gateway (1 Provider / 1 API Key / 1 Base URL / 1 Model dùng chung), dịch chương / dịch hàng loạt, lưu phiên bản (`Original` / `Translation` / `Edited`), quản lý theo `TextBlock`, sửa đoạn văn và dịch lại không mất bản gốc.
- **GĐ 4 – Novel Memory:** Phân tích ~10 chương đầu tạo bản mẫu; nhận diện nhân vật, bí danh, xưng hô, quan hệ, sự kiện, thuật ngữ; tự cập nhật theo chương; tra cứu ngữ cảnh chống spoiler theo `chapterOrder`; người dùng sửa & xác nhận.
- **GĐ 5 – Speech Script:** Phân tách lời dẫn & hội thoại, nhận diện người nói, cảm xúc, tốc độ/ngắt nghỉ, gán giọng đọc; liên kết chặt `SpeechSegment` ↔ `TextBlock` để đánh dấu `STALE` cục bộ khi sửa dịch.
- **GĐ 6 – Audiobook:** Local TTS (`synthesizeToFile`) + API TTS xuất chung sang Audio Segment Storage; phát thống nhất bằng Media3 (`ExoPlayer` + `MediaSessionService`); phát nền, nút tai nghe Bluetooth, highlight & tự cuộn theo đoạn, tự chuẩn bị chương kế tiếp, xuất audiobook.

### Giai đoạn Hoàn thiện (GĐ 7)
- Khôi phục tác vụ nền từ Room Task Queue khi app bị kill.
- Sao lưu & phục hồi (ZIP + JSON), quản lý dung lượng & Audio Cache Manager.
- Kiểm thử dữ liệu lớn (truyện 1.000+ chương), tối ưu hiệu năng.
- Sẵn sàng kiến trúc dữ liệu cho Server Sync (UUID, timestamp, soft delete).

---

## 3. Ngoài phạm vi v1.0 (Chưa làm ở giai đoạn đầu)

- Server Sync đa thiết bị thời gian thực (chỉ chuẩn bị schema).
- Override nhiều model AI riêng lẻ theo từng tác vụ (giữ 1 cấu hình AI mặc định toàn app).
- Vector Database / RAG trên thiết bị cho Novel Memory (dùng Deterministic Lookup + Rolling Context).
- Chuyển mã bắt buộc WAV → Opus/AAC cho mọi đoạn audio ngay từ đầu (đánh giá sau bằng benchmark thực tế).
- Đa nền tảng (iOS / Web / Desktop).

---

## 4. Khung đối chiếu UX với NovelForge v2.12.0 (Tùy chọn bổ sung)

> Không audit lại toàn bộ code hay kiến trúc NovelForge. Chỉ ghi nhận hành vi & UX cho 5 khu vực sau (có thể điền dần trước khi vào từng giai đoạn):

| Khu vực | Hành vi muốn giữ | UX muốn cải thiện | Cách làm không lặp lại |
| :--- | :--- | :--- | :--- |
| **1. Library & Novel Detail** | *(Ghi chú bổ sung)* | *(Ghi chú bổ sung)* | Nhồi logic tải/dịch trực tiếp vào ViewModel màn hình |
| **2. Reader** | *(Ghi chú bổ sung)* | *(Ghi chú bổ sung)* | Lưu text phẳng làm lệch highlight khi chỉnh sửa |
| **3. Import & Browser** | *(Ghi chú bổ sung)* | *(Ghi chú bổ sung)* | Tách 2 luồng parser riêng cho URL và Browser |
| **4. TTS & Player** | *(Ghi chú bổ sung)* | *(Ghi chú bổ sung)* | 2 đường phát riêng cho Local TTS và API TTS |
| **5. Quản lý nguồn** | *(Ghi chú bổ sung)* | *(Ghi chú bổ sung)* | Nhân bản cấu hình nguồn cho từng truyện thay vì theo domain |
