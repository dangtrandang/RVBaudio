# RVBaudio – Technical Specification v1.0

## 1. Tech Stack đã chốt

| Thành phần | Lựa chọn | Ghi chú |
| :--- | :--- | :--- |
| Ngôn ngữ | **Kotlin** | Coroutines + Flow |
| UI | **Jetpack Compose + Material 3** | Navigation Compose |
| DI | **Manual DI (`AppContainer`)** | Constructor Injection, chưa dùng Hilt/Koin ở v1 |
| Database | **Room** | KSP, Kotlinx Serialization cho JSON nhỏ |
| Serialization | **Kotlinx Serialization** | Chuẩn hóa JSON cho LLM & Storage |
| HTTP | **OkHttp** | Kết hợp interceptor cho User-Agent/Cookie |
| HTML Parsing | **Jsoup** | Chạy sau Fetcher & DOM Simplifier |
| Dynamic Web | **Android WebView** | Dùng chung CookieManager với OkHttp khi cần |
| Audio Playback | **AndroidX Media3** | `ExoPlayer` + `MediaSessionService` |
| Background | **WorkManager + Foreground Service** | Dựa trên Room `TaskQueue` |
| Min / Target SDK | **Min SDK 26 (Android 8.0) / Target SDK 35** | Đủ ổn định cho Media3, File API, Notification Channel |

---

## 2. Cấu trúc thư mục & Package (Single Android Module)

```
app/src/main/java/com/rvbaudio/
├── RvbAudioApp.kt              # Khởi tạo AppContainer
├── MainActivity.kt             # Host Compose Navigation
├── app/
│   ├── di/                     # AppContainer (Manual DI)
│   ├── navigation/             # NavGraph, Routes
│   └── theme/                  # Material 3 Theme, Reader Themes
├── core/
│   ├── database/               # RoomDatabase, DAOs, Entities, TypeConverters
│   ├── storage/                # FileStorageManager, AudioCacheManager
│   ├── network/                # HttpFetcher, WebViewFetcher, DomSimplifier
│   ├── ai/                     # AiGateway, AiConfig, ProviderAdapters
│   ├── tts/                    # TtsEngine, LocalAndroidTts, ApiTtsAdapter
│   ├── media/                  # Media3 PlaybackService, PlayerController
│   └── task/                   # TaskQueueManager, ForegroundTaskService, Workers
├── domain/
│   ├── model/                  # Novel, Chapter, ChapterVersion, TextBlock, PageSnapshot, SiteProfile, Memory, SpeechScript...
│   └── service/                # Pure business logic (TextBlockDiff, MemoryMatcher, StaleDetector)
├── data/
│   └── repository/             # NovelRepository, ChapterRepository, SiteProfileRepository...
└── feature/
    ├── home/                   # Trang chủ, tiếp tục đọc nhanh
    ├── library/                # Thư viện, lọc/sắp xếp, thêm truyện thủ công
    ├── novel/                  # Chi tiết truyện, danh sách chương, quản lý tải
    ├── reader/                 # Trình đọc, cài đặt font/màu, highlight TTS, sửa đoạn
    ├── webimport/              # Nhập URL, quản lý SiteProfile, kiểm tra nguồn
    ├── browser/                # WebView browser tích hợp
    ├── translation/            # Trạng thái dịch, dịch hàng loạt, đối chiếu bản gốc
    ├── memory/                 # Quản lý nhân vật, quan hệ, sự kiện, thuật ngữ
    ├── speech/                 # Xem & chỉnh sửa Speech Script, gán giọng
    ├── player/                 # Mini Player, Full Player, điều khiển audiobook
    └── settings/               # Cấu hình AI mặc định, TTS, Storage/Cache, Backup/Restore
```

### Quy tắc code cốt lõi
- Không tạo interface cho Repository/Service nếu chưa có >= 2 implementation hoặc nhu cầu test mock cụ thể.
- ViewModel chỉ giữ `UiState` (`StateFlow`) và gọi Manager/Repository — không chứa logic crawl, gọi LLM hay thao tác file trực tiếp.
- Mọi thao tác IO (Room, File, Network, TTS synth) chạy trên `Dispatchers.IO`.

---

## 3. Bố cục File Storage (Local-first)

Lưu trong `context.filesDir` (dữ liệu bền vững) và `context.cacheDir` (cache có thể xóa):

```
filesDir/
├── novels/
│   └── {novelId}/
│       ├── cover.jpg
│       └── chapters/
│           └── {chapterId}/
│               ├── ORIGINAL_{versionId}.json      # Snapshot TextBlock[] (bất biến)
│               ├── TRANSLATION_{versionId}.json   # Snapshot TextBlock[]
│               └── EDITED_{versionId}.json        # Snapshot TextBlock[]
├── audio/
│   └── {novelId}/
│       └── {chapterId}/
│           └── {audioSegmentId}.{ext}             # AudioSegment đã ghim offline (isPinned = true)
└── backups/
    └── rvbaudio_backup_{timestamp}.zip

cacheDir/
└── audio_cache/
    └── {novelId}/{chapterId}/{audioSegmentId}.{ext}  # AudioSegment tạm (quản lý bởi LRU Cache Manager)
```

### Quy trình ghi file an toàn (Atomic Write)
- Không giả định Room transaction bao trùm được filesystem.
- Mọi thao tác ghi file snapshot đều theo 4 bước: (1) ghi ra `{targetPath}.tmp` (flush + sync) → (2) xác minh kích thước, JSON parse và `contentHash` → (3) đổi tên nguyên tử sang `{targetPath}` → (4) cập nhật metadata (`status = READY`, `contentHash`) trong Room.

### Nguyên tắc Audio Cache Manager
- Phân loại 4 nhóm file audio:
  1. **Active / Prefetch:** Đang phát hoặc thuộc 1–2 chương kế tiếp → **không bao giờ xóa**.
  2. **Pinned Offline:** Người dùng chọn giữ offline / xuất audiobook → lưu ở `filesDir/audio/`, **không tự xóa**.
  3. **Stale:** `AudioSegment` thuộc `SpeechSegment` đã chuyển `STALE` do sửa bản dịch → **ưu tiên xóa ngay** khi chạy dọn dẹp.
  4. **Cache tạm:** Lưu ở `cacheDir/audio_cache/`, dọn theo **LRU** khi vượt ngưỡng dung lượng do người dùng cấu hình (không hard-code cứng 1–2GB).
- Chưa ép bước chuyển mã WAV → AAC/Opus ở v1; đo dung lượng & hiệu năng thực tế ở GĐ 6 rồi quyết định.

---

## 4. Các JSON Schema & Quan hệ dữ liệu lõi

### 4.1. `ChapterVersion` & `TextBlock` File Format (`{versionType}_{versionId}.json`)
Metadata phiên bản trong Room (`chapter_versions`) gồm: `id`, `chapterId`, `versionType` (`ORIGINAL` | `TRANSLATION` | `EDITED`), `revision`, `createdFromVersionId`, `status` (`DRAFT` | `GENERATING` | `READY` | `FAILED`), `isCurrent`, `filePath`, `contentHash`, `blockCount`, `wordCount`. Chỉ phiên bản `status = READY` mới được chọn làm `isCurrent` hoặc `chapters.activeVersionId`.

Snapshot `TextBlock[]` lưu trong File Storage:
```json
{
  "versionId": "uuid-version",
  "chapterId": "uuid-chapter",
  "versionType": "TRANSLATION",
  "revision": 1,
  "createdFromVersionId": "uuid-original-version",
  "blocks": [
    {
      "blockId": "uuid-block-1",
      "ordinal": 0,
      "text": "Đêm khuya, gió lạnh thổi qua hành lang dài.",
      "textHash": "sha256-of-normalized-text",
      "sourceBlockId": "uuid-original-block-1"
    }
  ]
}
```
- **Chuẩn hóa `textHash`:** Line-ending `\n`, trim khoảng trắng đầu/cuối, Unicode NFC → SHA-256.
- **Ổn định `blockId`:** Sửa nội dung trong đoạn tạo `ChapterVersion (EDITED)` mới và giữ nguyên `blockId` (chỉ đổi `textHash`); tách đoạn giữ `blockId` đoạn đầu và sinh `blockId` mới có `sourceBlockId` cho đoạn sau; gộp đoạn giữ `blockId` đoạn đầu; xóa đoạn loại `blockId` và đánh lại `ordinal` `0..N-1`.
- **Đồng bộ với `ReadingProgress`:** Lưu `lastChapterId`, `lastVersionId`, `lastBlockId`, `lastBlockOrdinal`, `scrollOffsetPx` để khôi phục vị trí an toàn theo chuỗi fallback khi đổi phiên bản hoặc khi block cũ bị xóa/gộp.

### 4.2. `SiteProfile` Rules JSON
```json
{
  "domain": "example-novel.com",
  "fetchStrategy": "HTTP_FIRST",
  "needsWebViewFor": ["TOC", "CHAPTER"],
  "metadataRules": {
    "titleSelector": "h1.novel-title",
    "authorSelector": ".author a",
    "descriptionSelector": ".synopsis",
    "coverSelector": ".cover img@src"
  },
  "tocRules": {
    "chapterLinkSelector": ".chapter-list a",
    "chapterUrlRegex": "/chapter-\\d+",
    "nextPageSelector": "a.next-page"
  },
  "chapterRules": {
    "titleSelector": "h2.chapter-title",
    "contentSelector": "#chapter-content",
    "removeSelectors": [".ads", ".watermark", "script"],
    "nextChapterSelector": "a.next-chap"
  }
}
```

### 4.3. `AI Gateway` Default Configuration
- Lưu bằng EncryptedSharedPreferences / DataStore (API Key không lưu plain text trong DB backup mặc định):
  - `provider`: `OPENAI_COMPATIBLE | GEMINI | ANTHROPIC`
  - `baseUrl`: `String`
  - `apiKey`: `String`
  - `model`: `String`
  - `timeoutSeconds`: `Int` (mặc định 60)

### 4.4. `SpeechScript`, `SpeechSegment` & `AudioSegment` (3 cấp tách biệt – GĐ 5–6)
Quan hệ: **`SpeechScript` (1) → (N) `SpeechSegment` (1) → (N) `AudioSegment`**.
Nội dung kịch bản (`SpeechSegment`) và kết quả render file audio (`AudioSegment`) tách hoàn toàn. Một `SpeechSegment` có thể có nhiều `AudioSegment` phân biệt bằng `renderConfigHash = SHA-256(ttsEngineType, voiceId, rate, pitch, audioFormat, spokenTextHash)`.

Ví dụ `SpeechScript` + `SpeechSegment` (đầu ra chuẩn hóa từ LLM / lưu trong Room):
```json
{
  "scriptId": "uuid-script",
  "chapterId": "uuid-chapter",
  "sourceVersionId": "uuid-translation-version",
  "status": "READY",
  "segments": [
    {
      "id": "uuid-speech-seg-1",
      "segmentOrder": 0,
      "sourceBlockId": "uuid-block-1",
      "sourceBlockHash": "sha256-of-normalized-text",
      "segmentType": "NARRATION",
      "speakerCharacterId": null,
      "emotion": "NEUTRAL",
      "speakingStyle": {
        "rate": 1.0,
        "pitch": 1.0,
        "pauseAfterMs": 350
      },
      "spokenText": "Đêm khuya, gió lạnh thổi qua hành lang dài.",
      "spokenTextHash": "sha256-of-spoken-text",
      "status": "ACTIVE"
    }
  ]
}
```

Ví dụ `AudioSegment` (kết quả render audio riêng biệt cho `uuid-speech-seg-1`):
```json
{
  "id": "uuid-audio-seg-1",
  "speechSegmentId": "uuid-speech-seg-1",
  "renderConfigHash": "sha256-of-engine-voice-rate-pitch-format-spokenHash",
  "ttsEngineType": "LOCAL_ANDROID",
  "voiceId": "vi-vn-x-gft-local",
  "audioFormat": "WAV",
  "filePath": "cacheDir/audio_cache/{novelId}/{chapterId}/uuid-audio-seg-1.wav",
  "durationMs": 3420,
  "fileSizeBytes": 150820,
  "isPinned": false,
  "status": "READY"
}
```
