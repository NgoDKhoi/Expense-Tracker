# Expense Tracker (Heo Đất AI)

Ứng dụng quản lý chi tiêu cá nhân **native Android (Java 17 thuần)** thiết kế theo trải nghiệm **Camera-First kiểu Locket**, kiến trúc **Offline-First + Multi-Module Clean Architecture (MVVM + Pure Dagger 2)**, tích hợp **On-Device Machine Learning (TensorFlow Lite v2)** và đồng bộ đám mây 2 chiều qua **Supabase**.

---

## 🌟 Tính năng nổi bật (Hiện trạng đã triển khai)

1. **Camera-First & Ghi nhận 4 chế độ (`Chi tiêu / Thu nhập / Cho mượn / Mượn`)**
   - Mở thẳng CameraX không độ trễ tại màn hình chính; hỗ trợ chụp hóa đơn/sản phẩm, chọn ảnh từ Gallery, hoặc **nhập liệu bằng giọng nói tiếng Việt** (`Voice` → bóc tách `45k`, `1tr2`, danh mục, thu/chi/cho mượn/mượn).
   - Overlay nhập liệu tinh gọn 4 chế độ (`Chi tiêu / Thu nhập / Cho mượn / Mượn`): tự hoán đổi chip danh mục sang `[Tên người | Hạn trả]` khi chọn Ký gửi, giữ ảnh biên nhận cục bộ và xem lại hóa đơn toàn màn hình vuốt dọc kiểu TikTok/Reels.

2. **Điều hướng Cử chỉ & Bong bóng Chat Head nổi (`MainActivity`)**
   - **Vuốt ngang (`ViewPager2` + `DepthPageTransformer`):** `Dashboard` (Trái) ⇄ `Camera / Receipt Detail` (Giữa) ⇄ `Receipt Grid 3 cột` (Phải).
   - **Bong bóng Chat Head AI Pet kéo thả (`FloatingChatHeadHelper`):** Nổi trên toàn bộ màn hình chính, hít cạnh Trái/Phải, đổi biểu cảm & màu Heo live theo chi tiêu trong ngày, chạm để mở khung chat nổi.

3. **Dashboard Phân tích, Đa ví, Sổ giao dịch & Hệ thống Ký gửi (5 Tabs)**
   - `DashboardOverviewFragment`: Biểu đồ `PieChart` / `BarChart` (MPAndroidChart) theo Ngày / Tháng / Năm, thống kê Thu/Chi/Tiết kiệm ròng và **AI Insights Card** dự báo cuối tháng + cảnh báo bất thường.
   - `WalletsFragment` & `HistoryFragment`: Quản lý nhiều ví & danh mục tùy chỉnh, tìm kiếm real-time, lọc Thu/Chi, vuốt xóa kèm Undo, và **xuất file CSV chuẩn UTF-8 BOM** mở trực tiếp trên Excel không lỗi dấu tiếng Việt.
   - `LoansFragment` (**Hệ thống Ký gửi — Room DB v11**): Quản lý Cho mượn / Mượn tách riêng khỏi bảng `transactions` (tác động động vào số dư `WalletWithBalance` mà không làm nhiễu biểu đồ Thu/Chi & Streak), 2 sub-tab *Đang mở* / *Đã hoàn thành*, 5 trạng thái GenZ (*Tiền Đang du hành*, *Lạc trôi*, *Hạ cánh an toàn*, *Đang quá cảnh*, *Đã hoàn trả*), trả từng phần / tất toán 1 chạm và luồng *Gửi tín hiệu vũ trụ* theo 3 giọng điệu `PiggyTone`.
   - `LeaderboardFragment` (**Bảng xếp hạng & Kết bạn 2 chiều thật trên Supabase**): So tài *Chuỗi liên tục* / *Tổng ngày đạt* trên 2 phạm vi *Toàn cầu* & *Bạn bè* thật (`public.friendships`), tìm `@username` thật, quản lý *Lời mời đến* (Chấp nhận / Từ chối), *Lời mời đã gửi* (Huỷ), *Huỷ kết bạn* và Empty State thân thiện cho Khách.

4. **Home Screen Widget `2×2` & Locket Settings**
   - `ReceiptWidgetProvider`: Widget màn hình chính hiển thị ảnh hóa đơn mới nhất (nén/downsample `480px`), tiến độ chi hôm nay / hạn mức ngày, và nút chụp nhanh mở thẳng Camera.
   - `AccountFragment` (BottomSheet kiểu Locket Settings): Quick Actions, trạng thái đồng bộ & thẻ Heo AI, ghim Widget (`requestPinAppWidget`), đổi tên hiển thị & mật khẩu, đổi đơn vị tiền tệ kèm **tỷ giá thực (`₫ / $ / €` từ `open.er-api.com`, cache 24h)** đồng bộ tức thì mọi màn hình, đổi hạn mức ngày, quản lý danh mục, chọn **Tính cách Heo Đất** (`GenZ` / `Gắt` / `Chuẩn`), báo lỗi/góp ý qua Email.

5. **Trợ lý Tài chính Heo Đất AI (`HYBRID`: TFLite On-Device `< 1ms` + Gemini Multi-Turn)**
   - **Module `:core:ml` (Offline 100%, 0 tốn quota API):**
     - `intent_classifier.tflite` (`298.14 KB`, Multi-scale Conv1D): Phân loại 9 ý định tài chính tiếng Việt (tính cả GenZ/không dấu/telex typo) trong `< 1 ms`.
     - `anomaly_autoencoder.tflite` (`7.13 KB`, Denoising Autoencoder `7→24→8→3→8→24→7`, `ROC-AUC = 0.9995`): Chấm điểm & giải thích lý do bất thường XAI (`LATE_NIGHT_SPEND`, `SPIKE_VS_CATEGORY`, `OVER_DAILY_LIMIT`, `BURST_FREQUENCY`).
   - **Unified Smart-Router Hybrid Companion (`AnalyzeFinancialQueryUseCase` + `OfflineCompanionResponder`):** Một mô hình Hybrid tự động duy nhất — câu hỏi số liệu chạy Local TFLite tức thì (`< 1 ms`); tâm sự, hỏi mở, gợi ý ăn uống/mua sắm hoặc hỏi **Ký gửi (Cho mượn/Mượn)** tự định tuyến qua **Gemini 2.0 Flash** nhớ ngữ cảnh 10 lượt kèm số liệu thật từ Room DB v11 và fallback mượt sang Small-Talk Offline khi mất mạng (hỗ trợ 3 phong cách `GenZ` / `Gắt` / `Chuẩn`; xem sơ đồ chi tiết tại [`ThuyetTrinh/AI_HYBRID_ARCHITECTURE.md`](ThuyetTrinh/AI_HYBRID_ARCHITECTURE.md)).

6. **Đăng nhập, Đồng bộ 2 chiều & Lưu ảnh Hóa đơn trên Cloud (`Supabase`)**
   - Đăng nhập bằng **Email / `@username` / OTP 6 số / Google OAuth Deep Link** (`expensetracker://auth-callback`).
   - Đồng bộ tăng dần 2 chiều qua PostgREST + **WorkManager** (`SyncWorker` + `NetworkChangeReceiver`) theo thứ tự `wallets → categories → storage (ảnh hóa đơn JPEG Q80 vào bucket private receipts) → transactions → loans`.

---

## 🏗️ Kiến trúc 5 Modules & Tech Stack

- **Ngôn ngữ:** Java 17 thuần (không dùng Kotlin).
- **Kiến trúc:** Multi-Module Clean Architecture + MVVM + Single-Activity (`MainActivity`), giao tiếp qua `Result<T>`.
- **Dependency Injection:** Pure Dagger 2 (`AppComponent`, `ViewModelModule`, `DaggerViewModelFactory`, `MlModule`).

```text
ExpenseTrackerApp/
├── app/                # Presentation Layer (MainActivity, 5-tab Dashboard, Widgets, Dagger 2 DI)
├── core/
│   ├── domain/         # Business Logic (Models, Repository Interfaces, UseCases, Persona & Companion)
│   ├── ml/             # On-Device ML (TensorFlow Lite 2.16.1, VietnameseTokenizer, SpendingFeatureExtractor)
│   ├── database/       # Local Data (Room DB v11, DAOs, Entities, SyncLocalImpl, WorkManager)
│   └── network/        # Remote Data (Retrofit: Supabase GoTrue/PostgREST/Storage/RPC, ExchangeRateApi, Gemini)
```

---

## 🔑 Cấu hình Môi trường & Supabase

### 1. Chạy các Schema SQL trên Supabase Dashboard (làm 1 lần cho project)
Vào **Supabase → SQL Editor → New query** và chạy lần lượt **6 file SQL** trong thư mục [`supabase/`](supabase/):
1. [`supabase/username_login.sql`](supabase/username_login.sql) — Bảng `profiles` & RPC `email_for_username` cho đăng nhập bằng `@username`.
2. [`supabase/sync_schema.sql`](supabase/sync_schema.sql) — 3 bảng `wallets`, `categories`, `transactions` + RLS theo `auth.uid()` cho đồng bộ 2 chiều.
3. [`supabase/receipt_storage.sql`](supabase/receipt_storage.sql) — Private storage bucket `receipts` & RLS policies cho đồng bộ ảnh hóa đơn.
4. [`supabase/leaderboard_schema.sql`](supabase/leaderboard_schema.sql) — Bảng `leaderboard_profiles` cho bảng xếp hạng tiết kiệm.
5. [`supabase/loans_schema.sql`](supabase/loans_schema.sql) — Bảng `loans` + RLS cho đồng bộ 2 chiều Hệ thống Ký gửi (DB v11).
6. [`supabase/friendships_schema.sql`](supabase/friendships_schema.sql) — Bảng `friendships` + RLS 2 chiều & 2 RPC (`search_user_by_username`, `get_my_friendships_with_profiles`).

> *(Tùy chọn Google OAuth)* Vào **Authentication → Providers → Google** bật Google Provider và thêm Redirect URL `expensetracker://auth-callback` trong **URL Configuration**.

### 2. Cấu hình `ExpenseTrackerApp/local.properties` (không commit lên Git)
```properties
sdk.dir=C:\\Users\\<USER>\\AppData\\Local\\Android\\Sdk
SUPABASE_URL=https://xxxxxxxx.supabase.co
SUPABASE_ANON_KEY=eyJhbGciOi...
GEMINI_API_KEY=AIzaSy...
```
- Thiếu key Supabase hoặc Gemini, app vẫn cài đặt & chạy hoàn toàn bình thường ở chế độ Khách Offline và Local TFLite AI.

---

## 🧪 Kiểm thử & ML Pipeline

### Build & Chạy Unit Test (tại `ExpenseTrackerApp/`)
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

### Tái huấn luyện TFLite v2 & Đồng bộ Artifacts (`ml/`)
Xem hướng dẫn chi tiết trong [`ml/README.md`](ml/README.md):
```powershell
# Tái sinh Dataset v2 cục bộ
python ml/scripts/build_intent_dataset_v2.py
python ml/scripts/build_spending_dataset_v2.py

# Đồng bộ 2 file ZIP Output từ Kaggle về ml/ + core/ml/assets + chạy Parity Unit Tests
powershell -ExecutionPolicy Bypass -File .\ml\scripts\sync_kaggle_artifacts.ps1

# Đo benchmark latency & RAM thật trên điện thoại Android qua ADB
powershell -ExecutionPolicy Bypass -File .\ml\scripts\run_usb_benchmark.ps1
```

---

## 🗺️ Trạng thái Phát triển (Roadmap)

- [x] **Phases 1 – 4:** Foundation Clean Arch, CameraX + Room v10 + Storage ảnh hóa đơn, Supabase Auth (OTP + Google OAuth) & Two-Way Sync, Home Widget `2×2`, Locket Settings, tỷ giá thực `₫/$/€`, Dagger 2.
- [x] **Phases 5.1 – 5.6:** On-Device ML (`:core:ml`), Hybrid Multi-Turn Companion Chat, Benchmark máy thật qua USB (`Samsung SM-A225F`), nâng cấp Dataset v2 & Retrain Kaggle (`intent_classifier.tflite` 298 KB, `anomaly_autoencoder.tflite` 7.1 KB).
- [x] **Phase 6.1 – 6.3:** Dọn tài nguyên legacy; **Hệ thống Ký gửi** (Room DB v11, Tab 5, Camera 4 chế độ, Supabase `loans_schema.sql`); **Hệ thống Kết bạn 2 chiều thật** (`friendships_schema.sql`, gỡ sạch mock leaderboard).
- [x] **Phase 7:** UI/UX Audit, Accessibility (`contentDescription` & `importantForAccessibility` chuẩn 100%), Responsive `360dp`, Currency Live-Sync toàn app, đối khớp 1:1 EN/VI (`420/420` keys, `0` key thừa) & cập nhật `README.md`.
- [ ] **Phase 8:** Security Hardening (Keystore Session & HTTPS-only), R8/ProGuard Release Optimization, USB Benchmark v2, GitHub Actions CI & Signed Release APK QA.
