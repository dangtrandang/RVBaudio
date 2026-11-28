# RVBaudio – Data Schema (Room + File Storage)

> **Quy ước chung:**
> - Thực thể chính dùng **UUID (`String`)** làm khóa chính (sẵn sàng cho Backup/Merge & Server Sync sau này).
> - Bảng liên kết có thể dùng khóa ghép.
> - Mọi timestamp dùng `Long` (epoch millis UTC).
> - `deletedAt: Long? = null` dùng cho soft-delete ở các thực thể cần đồng bộ.
> - **Phân tách phạm vi:** Phần A là **5 bảng Room triển khai ở GĐ 0–1**. Phần B là **schema thiết kế sẵn để triển khai ở GĐ 2–6 (KHÔNG tạo bảng ở GĐ 0–1)**.

---

# PHẦN A – SCHEMA TRIỂN KHAI Ở GĐ 0–1 (5 BẢNG CỐT LÕI)

## 1. `novels`
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh truyện |
| `titleOriginal` | `String` | Tên gốc |
| `titleTranslated` | `String?` | Tên đã dịch (null ở GĐ 1) |
| `author` | `String?` | Tác giả |
| `descriptionOriginal` | `String?` | Mô tả gốc |
| `descriptionTranslated` | `String?` | Mô tả đã dịch (null ở GĐ 1) |
| `coverPath` | `String?` | Đường dẫn local ảnh bìa trong `filesDir` |
| `sourceUrl` | `String?` | URL gốc (null nếu thêm thủ công ở GĐ 1) |
| `siteProfileId` | `String?` | Tham chiếu logic tới `site_profiles.id` (chưa gắn FK ở GĐ 0–1) |
| `readingStatus` | `String` | `READING`, `PLAN_TO_READ`, `COMPLETED`, `ON_HOLD`, `DROPPED` |
| `autoCheckUpdate` | `Boolean` | Mặc định `false` |
| `autoDownloadNew` | `Boolean` | Mặc định `false` |
| `createdAt` | `Long` | |
| `updatedAt` | `Long` | |
| `deletedAt` | `Long?` | Soft delete |

## 2. `chapters`
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh chương |
| `novelId` (FK, Index) | `String` | Tham chiếu `novels.id` (`ON DELETE CASCADE`) |
| `chapterOrder` | `Int` | Thứ tự chương (1, 2, 3...) — dùng để sort & chống spoiler |
| `titleOriginal` | `String` | Tiêu đề gốc |
| `titleTranslated` | `String?` | Tiêu đề đã dịch (null ở GĐ 1) |
| `sourceUrl` | `String?` | URL gốc của chương |
| `downloadStatus` | `String` | `NOT_DOWNLOADED`, `DOWNLOADING`, `DOWNLOADED`, `FAILED` |
| `translationStatus` | `String` | `NONE`, `QUEUED`, `TRANSLATING`, `TRANSLATED`, `FAILED` |
| `activeVersionId` | `String?` | Tham chiếu phiên bản `READY` đang hiển thị mặc định |
| `createdAt` | `Long` | |
| `updatedAt` | `Long` | |
| `deletedAt` | `Long?` | Soft delete |

## 3. `chapter_versions`
Mỗi bản ghi đại diện cho một **snapshot nội dung** lưu dưới dạng file JSON `TextBlock[]` trong File Storage.

| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh phiên bản |
| `chapterId` (FK, Index) | `String` | Tham chiếu `chapters.id` (`ON DELETE CASCADE`) |
| `versionType` | `String` | `ORIGINAL`, `TRANSLATION`, `EDITED` |
| `revision` | `Int` | Số thứ tự tăng dần trong cùng `(chapterId, versionType)` (bắt đầu từ 1) |
| `createdFromVersionId` | `String?` | Phiên bản nguồn trực tiếp (`null` với `ORIGINAL`; `ORIGINAL.id` với `TRANSLATION`; `TRANSLATION.id` hoặc `EDITED.id` trước với `EDITED`) |
| `status` | `String` | `DRAFT`, `GENERATING`, `READY`, `FAILED` |
| `isCurrent` | `Boolean` | `true` với phiên bản `READY` hiện hành của từng `(chapterId, versionType)` |
| `filePath` | `String` | Đường dẫn tới file JSON snapshot `TextBlock[]` trong `filesDir` |
| `contentHash` | `String` | SHA-256 của toàn bộ file snapshot (xác minh tính toàn vẹn) |
| `blockCount` | `Int` | Tổng số `TextBlock` trong snapshot |
| `wordCount` | `Int` | Tổng số từ |
| `modelUsed` | `String?` | Tên model AI (nếu do AI tạo) |
| `createdAt` | `Long` | |
| `updatedAt` | `Long` | |

**Ràng buộc bất biến:**
- Chỉ bản ghi có `status = READY` mới được đặt `isCurrent = true` hoặc gán vào `chapters.activeVersionId`.
- `ORIGINAL` không bao giờ bị ghi đè. `TRANSLATION` mới tạo bản ghi mới (`revision + 1`). Sửa 1 `TextBlock` tạo bản ghi `EDITED` mới (`createdFromVersionId` trỏ về phiên bản vừa sửa).
- Không dùng `parentVersionId` (thống nhất dùng duy nhất `createdFromVersionId` để tránh trùng chức năng).

### Định dạng File Storage cho `TextBlock` (không lưu toàn bộ text vào Room)
Lưu tại `filesDir/novels/{novelId}/chapters/{chapterId}/{versionType}_{versionId}.json`:
```json
{
  "versionId": "uuid-version",
  "chapterId": "uuid-chapter",
  "versionType": "ORIGINAL",
  "revision": 1,
  "blocks": [
    {
      "blockId": "uuid-block-1",
      "ordinal": 0,
      "text": "Đêm khuya, gió lạnh thổi qua hành lang dài.",
      "textHash": "sha256-of-normalized-text",
      "sourceBlockId": null
    }
  ]
}
```
- **Quy tắc chuẩn hóa hash:** Đưa line-ending về `\n`, trim khoảng trắng đầu/cuối, chuẩn hóa Unicode NFC → SHA-256.
- **Quy tắc ổn định `blockId`:** Sửa nội dung giữ nguyên `blockId` + đổi `textHash`; tách đoạn giữ `blockId` cho đoạn đầu và sinh `blockId` mới có `sourceBlockId` cho đoạn sau; gộp đoạn giữ `blockId` đoạn đầu; xóa đoạn loại `blockId` và đánh lại `ordinal` `0..N-1`.

## 4. `reading_progress`
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `novelId` (PK, FK) | `String` | 1-1 với `novels.id` (`ON DELETE CASCADE`) |
| `lastChapterId` | `String?` | Chương đang đọc dở |
| `lastVersionId` | `String?` | Phiên bản văn bản (`chapter_versions.id`) lúc lưu vị trí |
| `lastBlockId` | `String?` | `blockId` của đoạn đang đọc |
| `lastBlockOrdinal` | `Int` | Chỉ số `ordinal` dự phòng khi `lastBlockId` bị xóa/gộp |
| `scrollOffsetPx` | `Int` | Độ lệch pixel trong đoạn |
| `audioChapterId` | `String?` | Chương đang nghe dở (dùng ở GĐ 6) |
| `audioSegmentId` | `String?` | Đoạn audio đang nghe dở (dùng ở GĐ 6) |
| `audioPositionMs` | `Long` | Vị trí mili-giây trong đoạn audio (dùng ở GĐ 6) |
| `updatedAt` | `Long` | |

> **Chuỗi khôi phục vị trí:** (1) Khớp `lastVersionId` + `lastBlockId` (+ `scrollOffsetPx`) → (2) Khớp `blockId` hoặc `sourceBlockId` khi đổi phiên bản (`scrollOffsetPx = 0`) → (3) Kẹp `lastBlockOrdinal` / ánh xạ tỷ lệ vào `[0, blocks.lastIndex]` → (4) Mở đầu chương nếu rỗng. Không crash, không nhảy về đầu truyện.

## 5. `background_tasks` (Schema tối thiểu cho Task Queue ở GĐ 0)
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh tác vụ |
| `taskType` | `String` | `DOWNLOAD_CHAPTERS`, `TRANSLATE_CHAPTERS`, `ANALYZE_MEMORY`, `GENERATE_SCRIPT`, `SYNTH_AUDIO`, `CHECK_UPDATES` |
| `novelId` (Index) | `String?` | Truyện liên quan |
| `payloadJson` | `String` | Tham số tác vụ (VD: danh sách `chapterIds`) |
| `status` | `String` | `QUEUED`, `RUNNING`, `PAUSED`, `COMPLETED`, `FAILED`, `CANCELLED` |
| `autoResume` | `Boolean` | `true` = tự chuyển `RUNNING → QUEUED` khi app khởi động lại sau crash/kill |
| `totalItems` | `Int` | Tổng số mục |
| `completedItems` | `Int` | Số mục đã hoàn thành |
| `currentItemId` | `String?` | Mục đang xử lý để resume idempotent |
| `retryCount` | `Int` | Số lần đã thử lại |
| `maxRetries` | `Int` | Giới hạn thử lại (mặc định 3) |
| `errorMessage` | `String?` | Mã/mô tả lỗi gần nhất |
| `createdAt` | `Long` | |
| `updatedAt` | `Long` | |

---

# PHẦN B – SCHEMA THIẾT KẾ TRƯỚC (CHƯA TẠO BẢNG Ở GĐ 0–1)

## 6. `site_profiles` (Triển khai ở GĐ 2)
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh profile |
| `domain` (Unique) | `String` | VD: `example-novel.com` |
| `displayName` | `String` | Tên hiển thị |
| `rulesJson` | `String` | Chiến lược fetch + selector Metadata/TOC/Chapter + regex |
| `sourceType` | `String` | `BUILTIN`, `USER_CREATED`, `LLM_VERIFIED` |
| `healthStatus` | `String` | `HEALTHY`, `NEEDS_REVIEW`, `BROKEN` |
| `consecutiveFailures` | `Int` | Số lần lỗi liên tiếp |
| `version` | `Int` | Phiên bản rule |
| `createdAt` | `Long` | |
| `updatedAt` | `Long` | |

## 7. Nhóm Novel Memory (Triển khai ở GĐ 4)
Mọi bảng Memory đều lưu nguồn gốc rõ ràng và bắt buộc lọc `firstSeenChapterOrder <= currentChapterOrder` để chống spoiler:

- **`memory_characters`**: `id (UUID)`, `novelId (FK)`, `canonicalName`, `aliasesJson`, `pronouns`, `description`, `voiceProfileId?`, `sourceChapterId`, `firstSeenChapterOrder`, `lastUpdatedChapterOrder`, `confidenceStatus` (`CONFIRMED` | `INFERRED`), `evidenceSnippet?`, `createdAt`, `updatedAt`, `deletedAt`.
- **`memory_relationships`**: `id (UUID)`, `novelId (FK)`, `fromCharacterId`, `toCharacterId`, `relationType`, `addressingStyle`, `description`, `sourceChapterId`, `firstSeenChapterOrder`, `lastUpdatedChapterOrder`, `confidenceStatus`, `evidenceSnippet?`, `createdAt`, `updatedAt`.
- **`memory_terms`**: `id (UUID)`, `novelId (FK)`, `termOriginal`, `termTranslated`, `category` (`ITEM` | `SKILL` | `REALM` | `LOCATION` | `FACTION` | `OTHER`), `notes`, `sourceChapterId`, `firstSeenChapterOrder`, `lastUpdatedChapterOrder`, `confidenceStatus`, `evidenceSnippet?`, `createdAt`, `updatedAt`, `deletedAt`.
- **`memory_events`**: `id (UUID)`, `novelId (FK)`, `sourceChapterId`, `firstSeenChapterOrder`, `lastUpdatedChapterOrder`, `title`, `summary`, `involvedCharacterIdsJson`, `eventStatus` (`OPEN` | `RESOLVED`), `confidenceStatus`, `evidenceSnippet?`, `createdAt`, `updatedAt`.
- **`chapter_summaries`**: `chapterId (PK, FK)`, `novelId (FK)`, `chapterOrder`, `summaryText`, `keyCharactersJson`, `createdAt`, `updatedAt`.

## 8. Nhóm Speech Script & Audio – 3 cấp tách biệt (Triển khai ở GĐ 5–6)

Quan hệ: **`speech_scripts` (1) → (N) `speech_segments` (1) → (N) `audio_segments`**

### 8.1. `speech_scripts` (GĐ 5)
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh kịch bản |
| `chapterId` (FK, Index) | `String` | |
| `sourceVersionId` (FK) | `String` | `chapter_versions.id` dùng để tạo kịch bản |
| `status` | `String` | `GENERATING`, `READY`, `PARTIAL_STALE`, `FAILED` |
| `createdAt` | `Long` | |
| `updatedAt` | `Long` | |

### 8.2. `speech_segments` (GĐ 5 – chỉ chứa nội dung kịch bản, không chứa file audio)
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh đoạn kịch bản |
| `scriptId` (FK, Index) | `String` | Tham chiếu `speech_scripts.id` |
| `chapterId` (Index) | `String` | |
| `segmentOrder` | `Int` | Thứ tự đọc trong chương |
| `sourceBlockId` | `String` | Liên kết `TextBlock.blockId` (Highlight & Stale detection) |
| `sourceBlockHash` | `String` | `TextBlock.textHash` tại thời điểm sinh đoạn |
| `segmentType` | `String` | `NARRATION`, `DIALOGUE` |
| `speakerCharacterId` | `String?` | Tham chiếu `memory_characters.id` (nếu là hội thoại) |
| `emotion` | `String` | Cảm xúc đọc (`NEUTRAL`, `ANGRY`, `SAD`, `EXCITED`...) |
| `speakingStyleJson` | `String` | Tốc độ (`rate`), cao độ (`pitch`), ngắt nghỉ (`pauseAfterMs`) |
| `spokenText` | `String` | Văn bản đưa vào TTS |
| `spokenTextHash` | `String` | SHA-256 của `spokenText` |
| `status` | `String` | `ACTIVE`, `STALE` |
| `updatedAt` | `Long` | |

### 8.3. `audio_segments` (GĐ 6 – kết quả render file audio, nhiều bản render cho 1 `SpeechSegment`)
| Cột | Kiểu | Mô tả |
| :--- | :--- | :--- |
| `id` (PK) | `String` (UUID) | Định danh file audio render |
| `speechSegmentId` (FK, Index) | `String` | Tham chiếu `speech_segments.id` |
| `renderConfigHash` | `String` | SHA-256 của `(ttsEngineType, voiceId, rate, pitch, audioFormat, spokenTextHash)` |
| `ttsEngineType` | `String` | `LOCAL_ANDROID`, `API` |
| `voiceId` | `String` | Định danh giọng đọc |
| `filePath` | `String?` | Đường dẫn file trong `audio_cache/` hoặc `filesDir/audio/` |
| `audioFormat` | `String` | `WAV`, `MP3`, `M4A`, `OPUS` |
| `durationMs` | `Long` | Thời lượng đoạn |
| `fileSizeBytes` | `Long` | Phục vụ Audio Cache Manager |
| `isPinned` | `Boolean` | `true` = giữ offline, không bị xóa LRU |
| `status` | `String` | `PENDING`, `SYNTHESIZING`, `READY`, `FAILED` |
| `lastAccessedAt` | `Long` | Phục vụ chính sách LRU |
| `createdAt` | `Long` | |

- **Unique Index:** `(speechSegmentId, renderConfigHash)` — cho phép một `SpeechSegment` có nhiều file audio khác engine/giọng đọc và tái sử dụng cache chính xác.

---

## 9. Định hướng mở rộng Server Sync (Sau v1.0)
- Mọi thực thể cần đồng bộ đã có `id (UUID)`, `updatedAt`, `deletedAt`.
- Khi bổ sung sync sau này, thêm bảng `sync_metadata` và quy tắc giải quyết xung đột theo từng loại thực thể mà không phải thay đổi khóa chính hay cấu trúc bảng cốt lõi.
