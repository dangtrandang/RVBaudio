# RVBaudio – System Architecture

## 1. Nguyên tắc kiến trúc bất di bất dịch

1. **Một ứng dụng Android, một Gradle module ở v1:** Kotlin + Jetpack Compose + Material 3; chia package theo feature và tầng trách nhiệm logic, không chia multi-module sớm.
2. **Manual DI ở v1:** Dùng `AppContainer` + Constructor Injection, không thêm Hilt/Koin.
3. **Local-first & tách biệt Room / File Storage:** Room quản lý dữ liệu có cấu trúc & trạng thái; File Storage quản lý nội dung chương (`TextBlock`), ảnh bìa và audio. Không giả định Room transaction bao trùm được filesystem.
4. **Một pipeline nhập truyện duy nhất:** URL Import và Browser tích hợp đều tạo ra `PageSnapshot` và đi qua chung `ImportCoordinator` → `Extraction Pipeline`.
5. **Bản gốc bất biến & Versioning theo snapshot (`TextBlock`):** `ORIGINAL` không bao giờ bị ghi đè; `TRANSLATION` và `EDITED` là các snapshot phiên bản riêng. `TextBlock` có `blockId`, `ordinal`, `textHash`.
6. **AI Gateway dùng 1 cấu hình mặc định toàn app:** 1 Provider, 1 Base URL, 1 API Key, 1 Model cho mọi tác vụ AI ở v1. AI chỉ đề xuất; ứng dụng kiểm chứng và lưu trữ.
7. **Novel Memory là dữ liệu có cấu trúc (không dùng Vector DB ở v1):** Lưu trong Room có nguồn gốc & chống spoiler theo `chapterOrder`, độc lập với Prompt.
8. **Speech Script độc lập với TTS; TTS độc lập với Playback:** Tách 3 cấp `SpeechScript → SpeechSegment → AudioSegment`. Local TTS (`synthesizeToFile`) và API TTS cùng xuất file audio → phát chung qua một Media3 Playback Engine.
9. **Room Task Queue là nguồn sự thật cho trạng thái tác vụ:** Không giữ trạng thái job dài trong RAM hay gắn với vòng đời màn hình.

---

## 2. Phân tầng trách nhiệm logic

```
┌──────────────────────────────────────────────────────────────────────┐
│ Presentation Layer (Compose UI + ViewModel mỏng)                     │
│ Home · Library · Import · Browser · NovelDetail · Reader · Memory ·  │
│ Speech · Player · Settings                                           │
├──────────────────────────────────────────────────────────────────────┤
│ Application Layer (Điều phối nghiệp vụ – Coordinators / Managers)    │
│ LibraryManager · ImportCoordinator · DownloadManager · ReadingManager│
│ TranslationManager · MemoryManager · SpeechManager · PlaybackManager │
├──────────────────────────────────────────────────────────────────────┤
│ Domain Layer (Model thuần Kotlin + Quy tắc nghiệp vụ)                │
│ Novel · Chapter · ChapterVersion · TextBlock · PageSnapshot ·        │
│ SiteProfile · NovelMemory · SpeechScript · AudioSegment · Task       │
├──────────────────────────────────────────────────────────────────────┤
│ Infrastructure Layer (Thực thi kết nối hệ thống & bên ngoài)         │
│ Room DB · FileStorageManager · HttpFetcher/WebViewFetcher ·          │
│ AiGateway · Local/API TTS · Media3 Service · WorkManager/FgService   │
└──────────────────────────────────────────────────────────────────────┘
```

---

## 3. Bảy thiết kế lõi cần thống nhất

### 3.1. ChapterVersion & TextBlock (Triển khai lõi ở GĐ 0–1, mở rộng AI ở GĐ 3)
- Mỗi `ChapterVersion` là một **snapshot nội dung** lưu dưới dạng file JSON chứa danh sách `TextBlock` trong File Storage (không lưu toàn bộ văn bản chương trong Room).
- `ORIGINAL` bất biến. `TRANSLATION` mới không ghi đè `TRANSLATION` cũ. `EDITED` luôn có `createdFromVersionId` trỏ tới phiên bản vừa chỉnh sửa.
- **Chỉ phiên bản có `status = READY` mới được chọn làm `isCurrent` hoặc `chapters.activeVersionId`.**
- **Chuẩn hóa & Hash:** `TextBlock.textHash` là SHA-256 tính trên `text` đã chuẩn hóa (line-ending `\n`, trim khoảng trắng đầu/cuối, Unicode NFC).
- **Quy tắc ổn định `blockId` khi chỉnh sửa:**
  - Sửa nội dung trong đoạn: giữ nguyên `blockId`, tạo `ChapterVersion (EDITED)` mới và tính lại `textHash`.
  - Tách đoạn (split): đoạn đầu giữ `blockId` gốc (cập nhật `textHash`), các đoạn tách mới sinh `blockId` mới và gắn `sourceBlockId` trỏ về `blockId` gốc.
  - Gộp đoạn (merge): giữ `blockId` của đoạn đầu (cập nhật `textHash`), loại bỏ `blockId` của các đoạn bị gộp.
  - Xóa đoạn (delete): loại `blockId` khỏi snapshot mới và đánh lại `ordinal` liên tục `0..N-1`.

### 3.2. File Storage & Tính toàn vẹn dữ liệu (Triển khai từ GĐ 0)
Vì Room transaction không bao trùm filesystem, mọi thao tác ghi file (`TextBlock`, `SpeechScript`, audio) tuân theo **quy trình ghi an toàn 4 bước**:
1. **Ghi file tạm:** Ghi toàn bộ nội dung ra `{targetPath}.tmp` (flush + sync).
2. **Xác minh dữ liệu:** Kiểm tra kích thước > 0, parse xác thực định dạng (JSON) và tính `contentHash`.
3. **Hoàn tất file chính thức:** Đổi tên nguyên tử từ `{targetPath}.tmp` sang `{targetPath}` trong cùng thư mục.
4. **Cập nhật metadata trong Room:** Ghi/cập nhật bản ghi `ChapterVersion` với `status = READY` và `contentHash`.

**Phát hiện & phục hồi file thiếu/hỏng:**
- Khi đọc file, `FileStorageManager` kiểm tra tồn tại, parse JSON và đối chiếu `contentHash` (trả về `Success`, `MissingFile` hoặc `CorruptedFile`).
- **Phục hồi:** Không crash Reader. Nếu `EDITED`/`TRANSLATION` hỏng → tự lùi về phiên bản `READY` gần nhất (VD: bản dịch trước hoặc `ORIGINAL`) và cho phép dịch lại. Nếu `ORIGINAL` hỏng → đánh dấu cần tải lại (nếu có `sourceUrl`) hoặc báo import lại (nếu nhập thủ công). File `.tmp` mồ côi được dọn định kỳ.

### 3.3. Khôi phục ReadingProgress an toàn (Triển khai từ GĐ 1)
`ReadingProgress` lưu `lastChapterId`, `lastVersionId`, `lastBlockId`, `lastBlockOrdinal`, `scrollOffsetPx`. Khi mở chương hoặc đổi phiên bản (`Original` ↔ `Translation`, bản dịch mới, bản `Edited`):
1. Nếu trùng `lastVersionId` và tìm thấy `lastBlockId` → nhảy đúng `lastBlockId` + `scrollOffsetPx`.
2. Nếu khác phiên bản nhưng tìm thấy block có `blockId == lastBlockId` hoặc `sourceBlockId == lastBlockId` → nhảy tới đầu block đó (`scrollOffsetPx = 0`).
3. Nếu block cũ đã bị xóa/gộp → dùng `lastBlockOrdinal` (hoặc ánh xạ theo tỷ lệ vị trí `ordinal / totalBlocks` khi số đoạn chênh lệch lớn), kẹp an toàn trong `[0, blocks.lastIndex]`.
4. Nếu chương rỗng → mở đầu chương với trạng thái thông báo rõ ràng; tuyệt đối không crash hoặc nhảy về đầu truyện.

### 3.4. Web Extraction Pipeline & `PageSnapshot` (Thiết kế trước, triển khai GĐ 2)
Mọi nguồn đầu vào (URL Import và Browser tích hợp) đều tạo ra một đối tượng **`PageSnapshot`** thống nhất:
- `finalUrl`: URL cuối cùng sau redirect.
- `rawHtml`: HTML/DOM thu thập được.
- `capturedAt`: thời điểm thu thập (epoch millis).
- `fetchSource`: `HTTP` hoặc `WEBVIEW`.

**Phân tách trách nhiệm 7 thành phần:**
| Thành phần | Trách nhiệm |
| :--- | :--- |
| `HttpFetcher` | Tải HTML qua OkHttp, xử lý redirect → `PageSnapshot(HTTP)` |
| `WebViewFetcher` | Render trang JS / đăng nhập / Cloudflare (nền hoặc qua Browser) → `PageSnapshot(WEBVIEW)` |
| `DomSimplifier` | Lọc bỏ `<script>`, `<style>`, `<svg>`, attribute rác từ `rawHtml` để tối ưu cho Fallback & LLM |
| `SiteProfile` | Bộ quy tắc theo `domain` (chiến lược fetch, selector Metadata/TOC/Chapter, phân trang, regex) |
| `ReadabilityFallback` | Trích xuất khối nội dung chính khi chưa có `SiteProfile` hoặc profile hỏng |
| `ExtractionEngine` | Nhận `PageSnapshot` + `SiteProfile?` → xuất Metadata, TOC, Chapter Content |
| `LlmSiteAnalyzer` | Chỉ chạy khi chưa có rule; nhận DOM sau `DomSimplifier` → đề xuất profile → Validate → Test → Save |

- **Quy tắc an toàn:** LLM không bao giờ tự ghi đè `SiteProfile` đang hoạt động. Cả URL Import và Browser đều gọi chung `ImportCoordinator` → `Extraction Pipeline`.

### 3.5. AI Gateway & Novel Memory (Thiết kế trước, triển khai GĐ 3–4)
- **AI Gateway (GĐ 3):** Một cấu hình mặc định duy nhất toàn app (`Provider`, `Base URL`, `API Key`, `Model`) đi qua lớp `AiProviderAdapter` để chuẩn hóa lỗi/retry/timeout.
- **Novel Memory (GĐ 4):** Lưu trong Room (`memory_characters`, `memory_relationships`, `memory_terms`, `memory_events`, `chapter_summaries`). Mọi dữ kiện ghi rõ nguồn gốc (`sourceChapterId`, `firstSeenChapterOrder`, `lastUpdatedChapterOrder`, `confidenceStatus`, `evidenceSnippet?`). Truy xuất ngữ cảnh theo chương dùng Deterministic Lookup + Rolling Context (3–5 chương gần nhất + sự kiện đang mở), **bắt buộc lọc `firstSeenChapterOrder <= currentChapterOrder`** để chống spoiler.

### 3.6. Speech Script & Unified Media3 Playback (Thiết kế trước, triển khai GĐ 5–6)
Tách rạch ròi 3 cấp:
```
ChapterVersion (TextBlock[])
  └─ SpeechScript (gắn với 1 sourceVersionId)
       └─ SpeechSegment[] (nội dung đọc, người nói, cảm xúc, chỉ dẫn, sourceBlockId, sourceBlockHash)
            └─ AudioSegment[] (kết quả render theo renderConfigHash: Local TTS hoặc API TTS)
                  └─ Media3 Playback Engine (ExoPlayer + MediaSessionService)
```
- Một `SpeechSegment` có thể có nhiều `AudioSegment` (tạo bởi các engine/giọng/cấu hình khác nhau, phân biệt bằng `renderConfigHash`).
- Khi sửa một `TextBlock`, chỉ những `SpeechSegment` có `sourceBlockId` trùng và `sourceBlockHash` khác bị đánh dấu `STALE`.
- Local TTS (`synthesizeToFile`) và API TTS cùng xuất file audio → phát thống nhất qua Media3.

### 3.7. Task Queue & Ranh giới xử lý nền (Schema ở GĐ 0, Executor/Service ở GĐ 2–7)
| Thành phần | Trách nhiệm duy nhất |
| :--- | :--- |
| **Room (`background_tasks`)** | Nguồn sự thật về trạng thái, tiến độ, payload và `currentItemId` |
| **Task Executor** | Thực thi logic nghiệp vụ từng bước (idempotent), cập nhật tiến độ vào Room |
| **WorkManager** | Tác vụ định kỳ, trì hoãn hoặc cần OS retry (check chương mới, dọn cache) |
| **Foreground Service** | Tác vụ người dùng chủ động chạy liên tục cần hiển thị tiến độ (tải/dịch/gen audio hàng loạt) |
| **MediaSessionService** | Chỉ phụ trách phát audiobook nền và điều khiển Bluetooth/Notification |

**Phục hồi khi Android giết tiến trình / khởi động lại app:**
- Khi app khởi động, mọi bản ghi `background_tasks` đang kẹt ở `RUNNING` (do tiến trình cũ bị kill) không được để treo vĩnh viễn:
  - Tác vụ có thể tự tiếp tục (`autoResume = true`, `retryCount < maxRetries`) → chuyển về `QUEUED` giữ nguyên `completedItems` & `currentItemId` để executor chạy tiếp.
  - Tác vụ cần người dùng xác nhận hoặc hết lượt retry → chuyển sang `PAUSED` (hoặc `FAILED` với mã `INTERRUPTED_BY_SYSTEM`) để user bấm Resume thủ công.

---

## 4. Bốn luồng dữ liệu chính

- **Luồng A – Nhập truyện (GĐ 2):** `URL / Browser` → `PageSnapshot` → `ImportCoordinator` → `ExtractionEngine` → Lưu `Novel` & `Chapter[]` → Đẩy job tải chương vào `background_tasks`.
- **Luồng B – Dịch chương (GĐ 3):** `ChapterVersion (ORIGINAL)` → `TranslationManager` → `MemoryEngine.buildContext(chapterOrder)` → `AiGateway` → Ghi an toàn `ChapterVersion (TRANSLATION)` → Cập nhật trạng thái `READY`.
- **Luồng C – Cập nhật Memory (GĐ 4):** `Chapter mới` → `MemoryManager` → `AiGateway` đề xuất dữ kiện + `evidenceSnippet` → Đối chiếu Memory hiện có → Lưu `INFERRED` (không ghi đè `CONFIRMED`).
- **Luồng D – Nghe liên tục (GĐ 5–6):** `ChapterVersion` → `SpeechScript` → `SpeechSegment[]` → Tra cứu/render `AudioSegment` theo `renderConfigHash` → `Media3` phát + gửi `sourceBlockId` cho `Reader` highlight → Chuẩn bị chương kế tiếp ở nền.
