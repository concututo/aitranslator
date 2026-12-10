# AI Translator VN (NeoForge 1.21.1)

Mod **chỉ cài phía client** (không cần cài lên server), dịch nội dung game sang tiếng Việt bằng AI.

## Tính năng
- **Chat / thoại NPC / thông báo hệ thống**: giữ nguyên bản gốc, thêm dòng `[VI]` bên dưới.
- **Tooltip vật phẩm** (tùy chọn, mặc định tắt).
- **Sách trên tay**: `/aitrans book`.
- **Dịch hàng loạt file ngôn ngữ của một mod**: `/aitrans lang <modid>` → tạo resource pack
  `resourcepacks/AITranslator_VI`. Dịch một lần, chơi offline, không tốn API khi đang chơi.
- Cache bản dịch (`config/aitranslator-cache.json`), chạy bất đồng bộ, tự thử lại khi bị rate limit.
- Hỗ trợ **Claude (Anthropic)** và mọi API chuẩn OpenAI (OpenAI, Ollama chạy local miễn phí, OpenRouter, Gemini, LM Studio).

## Cách build
1. Cách dễ nhất: tải **MDK chính thức** `MDK-1.21.1-ModDevGradle` từ GitHub NeoForgeMDKs,
   chép đè `src/`, `build.gradle`, `gradle.properties`, `settings.gradle` của project này vào (giữ lại `gradlew`, `gradle/`).
   Hoặc nếu đã cài Gradle 8.8+: chạy `gradle wrapper`.
2. Cần **JDK 21**.
3. Build: `./gradlew build` → file mod nằm ở `build/libs/aitranslator-1.0.0.jar`.
4. Chạy thử: `./gradlew runClient`.
5. Nếu Gradle báo không có phiên bản plugin/NeoForge, sửa `neo_version` trong `gradle.properties`
   và version plugin `net.neoforged.moddev` trong `build.gradle` cho khớp MDK chính thức.

## Cài đặt ngay trong game (không cần sửa file)
`/aitrans key <API key>`, `/aitrans provider claude|openai`, `/aitrans model <tên>`, `/aitrans url <địa chỉ>`.

## Build tự động (không cần cài gì)
Đưa project lên GitHub → tab Actions → "Build mod" → Run workflow → tải artifact `aitranslator-jar`.

## Cấu hình bằng file (tùy chọn)
Chạy game 1 lần, rồi sửa `config/aitranslator-client.toml`:
- `provider = "ANTHROPIC"` và `apiKey` (hoặc đặt biến môi trường `AITRANS_API_KEY`).
- Dùng Ollama miễn phí: `provider = "OPENAI_COMPATIBLE"`, `baseUrl = "http://localhost:11434/v1"`, `model = "qwen2.5:7b"`, để trống apiKey.
- `extraContext`: mô tả cốt truyện/modpack để AI dịch sát nghĩa. `glossary`: bảng thuật ngữ `Anh=Việt; ...`.

## Lệnh và phím tắt
- Phím **K**: bật/tắt dịch tự động (đổi được trong Controls).
- `/aitrans on | off | status | clearcache`
- `/aitrans text <nội dung>`: dịch một đoạn bất kỳ
- `/aitrans book`: dịch sách đang cầm
- `/aitrans lang <modid>`: dịch file ngôn ngữ (Tab để gợi ý danh sách mod). Chạy lại để dịch tiếp phần còn thiếu.

## Dùng gói Việt hóa sau khi chạy `/aitrans lang`
1. Options → Resource Packs → bật **AITranslator_VI** (đưa lên trên cùng).
2. Options → Language → **Tiếng Việt**.
3. Nhấn F3+T để nạp lại.

## Lưu ý
- Nội dung nhiệm vụ lưu trong world (vd. FTB Quests) hoặc chữ viết cứng trong code mod không nằm trong file lang,
  mod này dịch được khi chúng hiện qua chat/tooltip/sách.
- API key lưu dạng văn bản thường trong config. Không chia sẻ file đó.
