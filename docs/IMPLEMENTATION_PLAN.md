# RVBaudio – Implementation Plan

> **Nguyên tắc triển khai:**
> - 8 giai đoạn (GĐ 0 → GĐ 7) theo chiều dọc; kết thúc mỗi giai đoạn có bản app chạy thật và nghiệm thu độc lập.
> - **Phạm vi GĐ 0–1 chỉ xây dựng Offline Library & Reader** với đúng 5 bảng Room lõi (`novels`, `chapters`, `chapter_versions`, `reading_progress`, `background_tasks`).
> - **Không** tạo trước các bảng `site_profiles`, `memory_*`, `speech_scripts`, `speech_segments`, `audio_segments` và **không** triển khai AI, Web Import, Worker, Foreground Service hay TTS trong GĐ 0–1.

---

## GĐ 0 – Project Foundation (Nền móng)

### Task 0.1 – Khởi tạo Android Project & Gradle Setup
- **Mục tiêu:** Dựng project Android single-module dùng Kotlin, Jetpack Compose, Material 3 chạy được trên emulator/thiết bị thật.
- **Phạm vi file / khu vực dự kiến:** `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `RvbAudioApp.kt`, `MainActivity.kt`.
- **Phụ thuộc:** Không.
- **Kết quả đầu ra:** Project cấu hình đầy đủ Compose, Navigation Compose, Room + KSP, Kotlinx Serialization, Coroutines/Flow; `minSdk = 26`, `targetSdk = 35`; không cài Hilt/Koin.
- **Cách kiểm thử:** Chạy `./gradlew assembleDebug` và cài đặt chạy thử trên emulator/thiết bị.
- **Điều kiện nghiệm thu:** Build thành công 0 lỗi; app khởi động hiển thị màn hình Compose không crash.

### Task 0.2 – Navigation, Theme & Manual DI (`AppContainer`)
- **Mục tiêu:** Dựng bộ khung điều hướng chính (Home, Library, Settings + route sang NovelDetail, Reader), Material 3 Theme (Light/Dark) và `AppContainer` quản lý dependency bằng Constructor Injection.
- **Phạm vi file / khu vực dự kiến:** `app/di/AppContainer.kt`, `app/navigation/RvbNavGraph.kt`, `app/navigation/Routes.kt`, `app/theme/*`.
- **Phụ thuộc:** Task 0.1.
- **Kết quả đầu ra:** Điều hướng mượt giữa các màn hình; `AppContainer` khởi tạo tập trung trong `RvbAudioApp`.
- **Cách kiểm thử:** Chuyển qua lại các tab, xoay màn hình, nhấn Back kiểm tra backstack và giữ state.
- **Điều kiện nghiệm thu:** Không crash, không giữ tham chiếu Activity trong `AppContainer`, build xanh.

### Task 0.3 – Room Database lõi (5 bảng), TextBlock Parser & FileStorageManager an toàn
- **Mục tiêu:** Cài đặt Room Database với đúng 5 bảng GĐ 0–1 (`novels`, `chapters`, `chapter_versions`, `reading_progress`, `background_tasks`) dùng UUID; xây `TextBlockParser` (tách đoạn, gán `blockId`, `ordinal`, chuẩn hóa & tính SHA-256 `textHash`) và `FileStorageManager` theo quy trình ghi file an toàn 4 bước (ghi `.tmp` → xác minh → đổi tên nguyên tử → cập nhật Room).
- **Phạm vi file / khu vực dự kiến:** `core/database/RvbDatabase.kt`, `core/database/entity/*` (5 entities), `core/database/dao/*`, `domain/model/TextBlock.kt`, `domain/service/TextBlockParser.kt`, `core/storage/FileStorageManager.kt`.
- **Phụ thuộc:** Task 0.2.
- **Kết quả đầu ra:** CRUD 5 bảng hoạt động; lưu/đọc snapshot `TextBlock[]` trong `filesDir` với xác minh `contentHash` và xử lý rõ `MissingFile` / `CorruptedFile`; export Room schema JSON. Không tạo bảng Memory, SiteProfile, SpeechScript, AudioSegment; chưa tạo Worker/Foreground Service.
- **Cách kiểm thử:** Unit test cho `TextBlockParser` (chuẩn hóa hash, tách đoạn), unit test cho `FileStorageManager` (ghi an toàn, phát hiện file thiếu/hỏng, dọn `.tmp`), và test CRUD cho 5 DAO.
- **Điều kiện nghiệm thu:** Toàn bộ unit test pass; không còn file `.tmp` sót lại sau khi ghi thành công; schema Room export đầy đủ.

---

## GĐ 1 – Library & Reader (MVP 1 – Trình đọc Offline thực tế)

### Task 1.1 – Quản lý Truyện (CRUD), Home & Library
- **Mục tiêu:** Hoàn thiện thao tác thêm, sửa, xóa truyện thủ công (tên, tác giả, mô tả, ảnh bìa local); màn hình Home hiển thị truyện đang đọc và đã thêm; màn hình Library hỗ trợ tìm kiếm, sắp xếp và lọc/đổi trạng thái đọc.
- **Phạm vi file / khu vực dự kiến:** `data/repository/NovelRepository.kt`, `feature/home/*`, `feature/library/*`.
- **Phụ thuộc:** Task 0.3.
- **Kết quả đầu ra:** Người dùng tạo/sửa/xóa truyện, chọn ảnh bìa lưu vào `filesDir/novels/{novelId}/cover.jpg`, tìm kiếm theo tên/tác giả, sắp xếp (mới đọc, mới thêm, tên A-Z), đổi `readingStatus`.
- **Cách kiểm thử:** Thêm 3 truyện, sửa metadata, đổi trạng thái, tìm kiếm, xóa 1 truyện, đóng hẳn app và mở lại kiểm tra dữ liệu.
- **Điều kiện nghiệm thu:** Mọi thao tác mượt trên UI thread, dữ liệu bền vững trong Room và file bìa không bị mất sau khi khởi động lại app.

### Task 1.2 – Chi tiết truyện, Danh sách chương & Import TXT
- **Mục tiêu:** Màn hình chi tiết truyện + danh sách chương; hỗ trợ import file `.txt` (hoặc dán văn bản) cho phép tách nhiều chương theo mẫu tiêu đề hoặc tạo 1 chương đơn, lưu thành `Chapter` + `ChapterVersion (ORIGINAL, status = READY, isCurrent = true)` dưới dạng file `TextBlock[]`.
- **Phạm vi file / khu vực dự kiến:** `data/repository/ChapterRepository.kt`, `domain/service/TxtImporter.kt`, `feature/novel/*`.
- **Phụ thuộc:** Task 1.1.
- **Kết quả đầu ra:** Import file `.txt` lớn không treo UI (`Dispatchers.IO`), hiển thị tiến độ import, xem danh sách chương theo `chapterOrder`, mở trực tiếp chương bất kỳ hoặc bấm "Đọc tiếp".
- **Cách kiểm thử:** Unit test `TxtImporter` (tách chương đa mẫu & chương đơn); test import thực tế 1 file TXT 20+ chương và 1 chương dài >10.000 từ.
- **Điều kiện nghiệm thu:** Tách chương chính xác, mỗi chương có snapshot `ORIGINAL` hợp lệ xác minh bằng `contentHash`, danh sách chương hiển thị nhanh.

### Task 1.3 – Reader Offline, Khôi phục vị trí an toàn & Tùy chỉnh đọc lâu dài
- **Mục tiêu:** Xây trình đọc hiển thị `TextBlock[]` theo từng chương (chỉ nạp chương đang đọc vào RAM, không nạp cả truyện), chuyển chương trước/sau, lưu & khôi phục chính xác `ReadingProgress` (có chuỗi fallback khi đổi phiên bản hoặc block không còn tồn tại), tùy chỉnh font/cỡ chữ/giãn dòng/màu nền, và thao tác đọc tiện lợi (chạm giữa ẩn/hiện thanh công cụ, chọn chương nhanh).
- **Phạm vi file / khu vực dự kiến:** `feature/reader/*`, `core/storage/ReaderPreferences.kt`, `domain/service/ReadingPositionResolver.kt`.
- **Phụ thuộc:** Task 1.2.
- **Kết quả đầu ra:** Reader cuộn mượt bằng `LazyColumn` theo `TextBlock`; lưu `lastChapterId`, `lastVersionId`, `lastBlockId`, `lastBlockOrdinal`, `scrollOffsetPx`; xử lý lịch sự khi file chương thiếu/hỏng (không crash); áp dụng ngay thay đổi font, cỡ chữ, giãn dòng, nền (Sáng/Tối/Sepia).
- **Cách kiểm thử:**
  - Unit test `ReadingPositionResolver` cho đủ 4 trường hợp fallback (khớp block, đổi version có `sourceBlockId`, block bị xóa/gộp fallback `ordinal`, chương rỗng).
  - Test thực tế: đọc đến giữa chương 3, đổi cỡ chữ/nền, force-close app, mở lại bấm "Đọc tiếp" kiểm tra nhảy đúng đoạn; test mở chương >10.000 từ kiểm tra độ mượt và RAM.
- **Điều kiện nghiệm thu:** Đạt 100% tiêu chí Mốc 1 (MVP 1) trong `MVP_CHECKLIST.md`.

---

## GĐ 2 – Web Import & Source Management (MVP 2)

### Task 2.1 – `PageSnapshot`, Web Fetchers & `DomSimplifier`
- **Mục tiêu:** Xây `PageSnapshot` làm đầu vào chung, `HttpFetcher` (OkHttp), `WebViewFetcher` (JS/Cookie) và `DomSimplifier`.
- **Phạm vi file / khu vực dự kiến:** `domain/model/PageSnapshot.kt`, `core/network/HttpFetcher.kt`, `core/network/WebViewFetcher.kt`, `core/network/DomSimplifier.kt`.
- **Phụ thuộc:** Task 0.3.
- **Kết quả đầu ra:** Trả về `PageSnapshot` thống nhất từ cả HTTP và WebView; `DomSimplifier` rút gọn DOM sạch.
- **Cách kiểm thử:** Unit test `DomSimplifier` với HTML fixture; test fetch trang tĩnh và trang JS.
- **Điều kiện nghiệm thu:** Fetch ổn định, hủy được coroutine, xử lý redirect đúng `finalUrl`.

### Task 2.2 – Bảng `site_profiles`, `ReadabilityFallback` & `ExtractionEngine`
- **Mục tiêu:** Tạo bảng Room `site_profiles` (migration từ GĐ 0–1), cài đặt `ExtractionEngine` và `ReadabilityFallback` nhận `PageSnapshot`.
- **Phạm vi file / khu vực dự kiến:** `core/database/entity/SiteProfileEntity.kt`, `core/database/dao/SiteProfileDao.kt`, `domain/service/ExtractionEngine.kt`, `domain/service/ReadabilityFallback.kt`.
- **Phụ thuộc:** Task 2.1.
- **Kết quả đầu ra:** Trích xuất Metadata, TOC, Chapter Content theo rule `SiteProfile` hoặc fallback; tự đếm `consecutiveFailures` và đánh dấu `NEEDS_REVIEW` khi lỗi.
- **Cách kiểm thử:** Unit test với bộ HTML fixture offline.
- **Điều kiện nghiệm thu:** Không tự ghi đè profile đang chạy; trích xuất sạch rác quảng cáo.

### Task 2.3 – `ImportCoordinator`, URL Import & Browser tích hợp
- **Mục tiêu:** Xây `ImportCoordinator` dùng chung cho URL Import và Browser tích hợp (duyệt web, vượt Cloudflare/đăng nhập, thêm truyện từ trang đang mở) và UI quản lý `SiteProfile`.
- **Phạm vi file / khu vực dự kiến:** `domain/service/ImportCoordinator.kt`, `feature/webimport/*`, `feature/browser/*`.
- **Phụ thuộc:** Task 2.2, Task 1.2.
- **Kết quả đầu ra:** Cả hai đường vào tạo `PageSnapshot` → gọi chung `ImportCoordinator` → lưu `Novel` & `Chapter[]`.
- **Cách kiểm thử:** Thêm truyện bằng URL và bằng Browser trên cùng nguồn; kiểm tra không trùng truyện.
- **Điều kiện nghiệm thu:** Một pipeline duy nhất, tái sử dụng `SiteProfile` theo domain.

### Task 2.4 – Task Executor, Foreground Download Service & Cập nhật chương mới
- **Mục tiêu:** Triển khai `TaskQueueManager`, `TaskRecoveryCoordinator` (xử lý `RUNNING` bị bỏ dở), Foreground Service tải hàng loạt (Pause/Resume/Cancel) và WorkManager kiểm tra chương mới định kỳ (12h/24h).
- **Phạm vi file / khu vực dự kiến:** `core/task/*`, `feature/novel/*`.
- **Phụ thuộc:** Task 2.3.
- **Kết quả đầu ra:** Tải 1 chương / theo khoảng / toàn bộ bền vững khi tắt màn hình hoặc kill app; cập nhật TOC định kỳ.
- **Cách kiểm thử:** Tải 30 chương, Pause giữa chừng, kill app mở lại kiểm tra phục hồi trạng thái từ `background_tasks`.
- **Điều kiện nghiệm thu:** Đạt 100% tiêu chí Mốc 2 (MVP 2) trong `MVP_CHECKLIST.md`.

---

## GĐ 3 – AI Translation

### Task 3.1 – `AiGateway` (1 cấu hình mặc định) & Cài đặt AI
- **Mục tiêu:** Xây `AiGateway` với 1 cấu hình mặc định (`Provider`, `Base URL`, `API Key`, `Model`), lớp `AiProviderAdapter`, tải danh sách model, test API, retry/timeout.
- **Phạm vi file / khu vực dự kiến:** `core/ai/*`, `feature/settings/AiSettingsScreen.kt`.
- **Phụ thuộc:** Task 0.2.
- **Kết quả đầu ra:** Mọi tác vụ AI gọi thống nhất qua `AiGateway`; API Key lưu an toàn.
- **Cách kiểm thử:** Unit test parse/retry lỗi; test kết nối API thật.
- **Điều kiện nghiệm thu:** Test API báo lỗi/thành công rõ ràng, cấu hình dùng chung toàn app.

### Task 3.2 – Dịch chương, Dịch hàng loạt & Versioning (`TRANSLATION`)
- **Mục tiêu:** Dịch 1 chương hoặc hàng loạt qua `background_tasks`; ghi an toàn `ChapterVersion (TRANSLATION, createdFromVersionId = originalId, revision + 1)` với `TextBlock[]`; chỉ chuyển `isCurrent = true` khi `status = READY`.
- **Phạm vi file / khu vực dự kiến:** `domain/service/TranslationManager.kt`, `feature/translation/*`, `feature/reader/*`.
- **Phụ thuộc:** Task 3.1, Task 1.3, Task 2.4.
- **Kết quả đầu ra:** Chuyển Bản gốc ↔ Bản dịch giữ nguyên vị trí đọc (qua `ReadingPositionResolver`); dịch lại không xóa bản cũ khi lỗi; tự dịch tên & mô tả truyện.
- **Cách kiểm thử:** Dịch 5 chương, ngắt mạng khi đang dịch lại để xác minh bản cũ còn nguyên.
- **Điều kiện nghiệm thu:** `ORIGINAL` bất biến, chuyển đổi bản dịch tức thì.

### Task 3.3 – Sửa `TextBlock` (`EDITED` version) & `LlmSiteAnalyzer`
- **Mục tiêu:** Cho phép sửa/tách/gộp/xóa `TextBlock` trong Reader sinh `ChapterVersion (EDITED)` theo đúng quy tắc ổn định `blockId`; nối `AiGateway` vào `LlmSiteAnalyzer` (Validate → Test → Save).
- **Phạm vi file / khu vực dự kiến:** `feature/reader/BlockEditDialog.kt`, `domain/service/VersionEditService.kt`, `domain/service/LlmSiteAnalyzer.kt`.
- **Phụ thuộc:** Task 3.2, Task 2.2.
- **Kết quả đầu ra:** Sửa đoạn văn tạo snapshot `EDITED` hợp lệ, giữ `blockId` đoạn không đổi; LLM đề xuất `SiteProfile` qua bước kiểm tra thực tế.
- **Cách kiểm thử:** Unit test `VersionEditService` (sửa/tách/gộp/xóa block); test `LlmSiteAnalyzer` trên trang chưa có rule.
- **Điều kiện nghiệm thu:** Đạt 100% tiêu chí Mốc 3 trong `MVP_CHECKLIST.md`.

---

## GĐ 4 – Novel Memory

### Task 4.1 – Bảng Room Memory & UI quản lý Memory
- **Mục tiêu:** Tạo 5 bảng `memory_*` + `chapter_summaries` (migration) kèm đầy đủ trường nguồn gốc (`sourceChapterId`, `firstSeenChapterOrder`, `lastUpdatedChapterOrder`, `confidenceStatus`, `evidenceSnippet`); xây UI xem/sửa/xác nhận.
- **Phạm vi file / khu vực dự kiến:** `core/database/entity/MemoryEntities.kt`, `core/database/dao/MemoryDao.kt`, `feature/memory/*`.
- **Phụ thuộc:** Task 0.3, Task 3.1.
- **Kết quả đầu ra:** CRUD Memory đầy đủ; query chống spoiler `firstSeenChapterOrder <= N`.
- **Cách kiểm thử:** Unit test DAO lọc chống spoiler.
- **Điều kiện nghiệm thu:** Dữ kiện chương tương lai không bao giờ lọt vào truy vấn chương hiện tại.

### Task 4.2 – Phân tích 10 chương đầu & Cập nhật tăng dần
- **Mục tiêu:** Trích xuất bản mẫu Memory từ ~10 chương đầu và cập nhật khi đọc chương mới; không ghi đè dữ kiện `CONFIRMED`, ghi nhận mục mơ hồ để hỏi user.
- **Phạm vi file / khu vực dự kiến:** `domain/service/MemoryManager.kt`, `domain/service/MemoryMerger.kt`.
- **Phụ thuộc:** Task 4.1.
- **Kết quả đầu ra:** Dữ kiện AI sinh ra gắn `INFERRED` + `evidenceSnippet`; merge an toàn không trùng lặp.
- **Cách kiểm thử:** Unit test `MemoryMerger` với dữ kiện `CONFIRMED` vs `INFERRED`.
- **Điều kiện nghiệm thu:** Parse JSON an toàn, bảo vệ dữ liệu người dùng xác nhận.

### Task 4.3 – Tích hợp Memory Context Lookup vào Translation
- **Mục tiêu:** Xây `MemoryContextBuilder` (Deterministic Lookup nhân vật/bí danh/thuật ngữ xuất hiện trong chương + disambiguation + tóm tắt 3–5 chương gần nhất + sự kiện `OPEN`, lọc `<= chapterOrder`) và nối vào `TranslationManager`.
- **Phạm vi file / khu vực dự kiến:** `domain/service/MemoryContextBuilder.kt`, `domain/service/TranslationManager.kt`.
- **Phụ thuộc:** Task 4.2, Task 3.2.
- **Kết quả đầu ra:** Dịch chương N nhận đúng ngữ cảnh liên quan, nhất quán xưng hô/thuật ngữ.
- **Cách kiểm thử:** Unit test lọc ngữ cảnh; test dịch 2 chương liên tiếp sau khi sửa thuật ngữ.
- **Điều kiện nghiệm thu:** Đạt 100% tiêu chí Mốc 4 trong `MVP_CHECKLIST.md`.

---

## GĐ 5 – Speech Script

### Task 5.1 – Bảng `speech_scripts` & `speech_segments` + Bộ sinh kịch bản & `StaleSegmentDetector`
- **Mục tiêu:** Tạo bảng `speech_scripts` và `speech_segments` (tách riêng với audio); sinh kịch bản lời dẫn/hội thoại/người nói/cảm xúc gắn `sourceBlockId` + `sourceBlockHash`; cài đặt `StaleSegmentDetector`.
- **Phạm vi file / khu vực dự kiến:** `core/database/entity/SpeechEntities.kt`, `domain/service/SpeechScriptManager.kt`, `domain/service/StaleSegmentDetector.kt`.
- **Phụ thuộc:** Task 3.3, Task 4.1.
- **Kết quả đầu ra:** Khi tạo bản `EDITED` sửa 1 đoạn văn, chỉ những `SpeechSegment` có `sourceBlockId` trùng và `sourceBlockHash` khác chuyển sang `STALE`.
- **Cách kiểm thử:** Unit test `StaleSegmentDetector` cho các ca sửa, tách, gộp, xóa block.
- **Điều kiện nghiệm thu:** Phát hiện stale chính xác tới từng đoạn.

### Task 5.2 – UI Chỉnh sửa Speech Script & Gán giọng nhân vật
- **Mục tiêu:** Cho phép user chỉnh sửa người nói, cảm xúc, tốc độ/ngắt nghỉ từng `SpeechSegment` và gán giọng đọc mặc định cho nhân vật trong `NovelMemory`.
- **Phạm vi file / khu vực dự kiến:** `feature/speech/*`.
- **Phụ thuộc:** Task 5.1.
- **Kết quả đầu ra:** Sửa 1 segment cập nhật `spokenTextHash` và yêu cầu render lại đúng segment đó (theo `renderConfigHash` mới).
- **Cách kiểm thử:** Đổi giọng/cảm xúc 1 câu thoại, kiểm tra các segment khác không bị ảnh hưởng.
- **Điều kiện nghiệm thu:** UI phân biệt rõ lời dẫn/hội thoại và trạng thái `ACTIVE` / `STALE`.

---

## GĐ 6 – Audiobook (TTS & Media3 Playback)

### Task 6.1 – Bảng `audio_segments`, Local/API TTS Adapters & `AudioCacheManager`
- **Mục tiêu:** Tạo bảng `audio_segments` (có `renderConfigHash` và unique index `(speechSegmentId, renderConfigHash)`); chuẩn hóa Android `TextToSpeech.synthesizeToFile()` và API TTS cùng xuất file; cài đặt `AudioCacheManager` (LRU cho cache, bảo vệ file active/pinned).
- **Phạm vi file / khu vực dự kiến:** `core/database/entity/AudioSegmentEntity.kt`, `core/tts/*`, `core/storage/AudioCacheManager.kt`.
- **Phụ thuộc:** Task 5.1.
- **Kết quả đầu ra:** 1 `SpeechSegment` có thể lưu nhiều bản render khác engine/giọng; dọn cache không xóa file đang phát hoặc đã ghim.
- **Cách kiểm thử:** Test synth 5 đoạn Local TTS + 5 đoạn API TTS; unit test LRU eviction.
- **Điều kiện nghiệm thu:** File từ cả 2 nguồn phát chuẩn qua ExoPlayer.

### Task 6.2 – Media3 Playback Service, Mini Player & Reader Highlight
- **Mục tiêu:** Xây `MediaSessionService` + `ExoPlayer` phát nối tiếp `AudioSegment`, hỗ trợ phát nền, Bluetooth, lưu vị trí nghe và đồng bộ `sourceBlockId` để Reader highlight + tự cuộn.
- **Phạm vi file / khu vực dự kiến:** `core/media/*`, `feature/player/*`, `feature/reader/*`.
- **Phụ thuộc:** Task 6.1, Task 1.3.
- **Kết quả đầu ra:** Phát liên tục mượt giữa các đoạn/chương; điều khiển được từ màn hình khóa và tai nghe Bluetooth.
- **Cách kiểm thử:** Test thực tế khóa màn hình, bấm nút media/Bluetooth, kiểm tra highlight đúng đoạn.
- **Điều kiện nghiệm thu:** Không gián đoạn giữa các đoạn, lưu đúng vị trí nghe.

### Task 6.3 – Prefetch chương kế tiếp & Xuất Audiobook
- **Mục tiêu:** Tự động kiểm tra dịch → Speech Script → sinh audio chương kế tiếp ở nền trước khi chương hiện tại hết; hỗ trợ ghép/xuất file audiobook.
- **Phạm vi file / khu vực dự kiến:** `core/media/NextChapterPrefetcher.kt`, `domain/service/AudiobookExporter.kt`.
- **Phụ thuộc:** Task 6.2, Task 3.2.
- **Kết quả đầu ra:** Chuyển chương liên tục kể cả khi chương sau chưa dịch; xuất được file audiobook nghe độc lập.
- **Cách kiểm thử:** Nghe xuyên qua ranh giới 2 chương khi chương 2 chưa có audio.
- **Điều kiện nghiệm thu:** Đạt 100% tiêu chí Mốc 5 trong `MVP_CHECKLIST.md`.

---

## GĐ 7 – Hoàn thiện & Ổn định dài hạn

### Task 7.1 – Backup / Restore (ZIP + JSON) & Quản lý dung lượng
- **Mục tiêu:** Xuất/nhập gói Backup ZIP (DB JSON + `TextBlock` + metadata, không lộ API Key mặc định), màn hình quản lý dung lượng & dọn cache/file mồ côi.
- **Phạm vi file / khu vực dự kiến:** `domain/service/BackupManager.kt`, `feature/settings/StorageScreen.kt`.
- **Phụ thuộc:** Task 2.4, Task 6.1.
- **Kết quả đầu ra:** Chuyển dữ liệu sang máy khác khôi phục toàn vẹn nhờ UUID.
- **Cách kiểm thử:** Backup → xóa dữ liệu app → Restore và đối chiếu toàn bộ truyện, tiến độ, Memory.
- **Điều kiện nghiệm thu:** Khôi phục chính xác, không mất dữ liệu.

### Task 7.2 – Stress Test dữ liệu lớn & Tối ưu hiệu năng
- **Mục tiêu:** Kiểm thử với truyện 1.000+ chương, tối ưu index Room, phân trang danh sách chương, kiểm tra bộ nhớ Reader & ổn định phát nền >1 giờ.
- **Phạm vi file / khu vực dự kiến:** `core/database/*`, `feature/novel/*`, `feature/reader/*`, `core/media/*`.
- **Phụ thuộc:** Task 7.1.
- **Kết quả đầu ra:** Mở danh sách 1.000+ chương <300ms, Reader mượt, không rò rỉ bộ nhớ.
- **Cách kiểm thử:** Sinh dữ liệu 1.000 chương đo thời gian load & memory profiler.
- **Điều kiện nghiệm thu:** Đạt 100% tiêu chí Mốc 6 trong `MVP_CHECKLIST.md`.
