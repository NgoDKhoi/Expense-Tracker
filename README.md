# Expense Tracker (Heo Đất AI)

Ứng dụng quản lý chi tiêu cá nhân **native Android (Java 17 thuần)** thiết kế theo trải nghiệm **Camera-First kiểu Locket**, kiến trúc **Offline-First + Multi-Module Clean Architecture (MVVM + Pure Dagger 2)**, tích hợp **On-Device Machine Learning (TensorFlow Lite v2)** và đồng bộ đám mây 2 chiều qua **Supabase**.

---

## 🌟 Tính năng nổi bật (Hiện trạng đã triển khai)

1. **Camera-First & Ghi nhận siêu tốc (Locket-style Capture)**
   - Mở thẳng CameraX không độ trễ tại màn hình chính; hỗ trợ chụp hóa đơn/sản phẩm, chọn ảnh từ Gallery, hoặc **nhập liệu bằng giọng nói tiếng Việt** (`Voice` → bóc tách `45k`, `1tr2`, danh mục, thu/chi).
   - Bổ sung nhanh số tiền, danh mục động, ghi chú, ngày giao dịch và xem lại hóa đơn dạng toàn màn hình vuốt dọc kiểu TikTok/Reels.

2. **Điều hướng Cử chỉ & Bong bóng Chat Head nổi (`MainActivity`)**
   - **Vuốt ngang (`ViewPager2` + `DepthPageTransformer`):** `Dashboard` (Trái) ⇄ `Camera / Receipt Detail` (Giữa) ⇄ `Receipt Grid 3 cột` (Phải).
   - **Bong bóng Chat Head AI Pet kéo thả (`FloatingChatHeadHelper`):** Nổi trên toàn bộ màn hình chính, hít cạnh Trái/Phải, đổi biểu cảm & màu Heo live theo chi tiêu trong ngày, chạm để mở khung chat nổi.

3. **Dashboard Phân tích & Quản lý Đa ví / Danh mục**
   - `DashboardOverviewFragment`: Biểu đồ `PieChart` / `BarChart` (MPAndroidChart) theo Ngày / Tháng / Năm, thống kê Thu/Chi/Tiết kiệm ròng và **AI Insights Card** dự báo cuối tháng + cảnh báo bất thường.
   - `WalletsFragment` & `HistoryFragment`: Quản lý nhiều ví & danh mục tùy chỉnh, tìm kiếm real-time, lọc Thu/Chi, vuốt xóa kèm Undo, và **xuất file CSV chuẩn UTF-8 BOM** mở trực tiếp trên Excel không lỗi dấu tiếng Việt.

4. **Home Screen Widget `2×2` & Locket Settings**
   - `ReceiptWidgetProvider`: Widget màn hình chính hiển thị ảnh hóa đơn mới nhất (nén/downsample `480px`), tiến độ chi hôm nay / hạn mức ngày, và nút chụp nhanh mở thẳng Camera.
   - `AccountFragment` (BottomSheet kiểu Locket Settings): Quick Actions, trạng thái đồng bộ & thẻ Heo AI, ghim Widget (`requestPinAppWidget`), đổi tên hiển thị & mật khẩu, đổi đơn vị tiền tệ kèm **tỷ giá thực (`₫ / $ / €` từ `open.er-api.com`, cache 24h)**, đổi hạn mức ngày, quản lý danh mục, chọn chế độ Trợ lý AI, báo lỗi/góp ý qua Email.

5. **Trợ lý Tài chính Heo Đất AI (`HYBRID`: TFLite On-Device `< 1ms` + Gemini Multi-Turn)**
   - **Module `:core:ml` (Offline 100%, 0 tốn quota API):**
     - `intent_classifier.tflite` (`298.14 KB`, Multi-scale Conv1D): Phân loại 9 ý định tài chính tiếng Việt (tính cả GenZ/không dấu/telex typo) trong `< 1 ms`.
     - `anomaly_autoencoder.tflite` (`7.13 KB`, Denoising Autoencoder `7→24→8→3→8→24→7`, `ROC-AUC = 0.9995`): Chấm điểm & giải thích lý do bất thường XAI (`LATE_NIGHT_SPEND`, `SPIKE_VS_CATEGORY`, `OVER_DAILY_LIMIT`, `BURST_FREQUENCY`).
   - **Hybrid Multi-Turn Companion (`AnalyzeFinancialQueryUseCase` + `OfflineCompanionResponder`):** Câu hỏi số liệu tài chính chạy Local TFLite tức thì; tâm sự, hỏi mở, gợi ý ăn uống/mua sắm chuyển qua **Gemini 2.0 Flash** nhớ ngữ cảnh 10 lượt gần nhất và tự fallback mượt sang Small-Talk Offline khi mất mạng (hỗ trợ 3 phong cách `GenZ` / `Gắt` / `Chuẩn`, 3 chế độ `Hybrid` / `Local TFLite` / `Gemini Cloud`).

6. **Đăng nhập, Đồng bộ 2 chiều & Lưu ảnh Hóa đơn trên Cloud (`Supabase`)**
   - Đăng nhập bằng **Email / `@username` / OTP 6 số / Google OAuth Deep Link** (`expensetracker://auth-callback`).
   - Đồng bộ tăng dần 2 chiều qua PostgREST + **WorkManager** (`SyncWorker` + `NetworkChangeReceiver`) theo thứ tự `wallets → categories → storage (ảnh hóa đơn JPEG Q80 vào bucket private receipts) → transactions`.

---

## 🏗️ Kiến trúc 5 Modules & Tech Stack

- **Ngôn ngữ:** Java 17 thuần (không dùng Kotlin).
- **Kiến trúc:** Multi-Module Clean Architecture + MVVM + Single-Activity (`MainActivity`), giao tiếp qua `Result<T>`.
- **Dependency Injection:** Pure Dagger 2 (`AppComponent`, `ViewModelModule`, `DaggerViewModelFactory`, `MlModule`).

```text
ExpenseTrackerApp/
├── app/                # Presentation Layer (MainActivity, Fragments, ViewModels, ReceiptWidgetProvider, Dagger 2 DI)
├── core/
│   ├── domain/         # Business Logic (Models, Repository Interfaces, 17 UseCases, Persona & Companion)
│   ├── ml/             # On-Device ML (TensorFlow Lite 2.16.1, VietnameseTokenizer, SpendingFeatureExtractor)
│   ├── database/       # Local Data (Room DB v10, DAOs, Entities, SyncLocalImpl, WorkManager)
│   └── network/        # Remote Data (Retrofit: Supabase GoTrue/PostgREST/Storage, ExchangeRateApi, Gemini 2.0 Flash)
```

---

## 🔑 Cấu hình Môi trường & Supabase

### 1. Chạy các Schema SQL trên Supabase Dashboard (làm 1 lần cho project)
Vào **Supabase → SQL Editor → New query** và chạy lần lượt **4 file SQL** trong thư mục [`supabase/`](supabase/):
1. [`supabase/username_login.sql`](supabase/username_login.sql) — Bảng `profiles` & RPC `email_for_username` cho đăng nhập bằng `@username`.
2. [`supabase/sync_schema.sql`](supabase/sync_schema.sql) — 3 bảng `wallets`, `categories`, `transactions` + RLS theo `auth.uid()` cho đồng bộ 2 chiều.
3. [`supabase/receipt_storage.sql`](supabase/receipt_storage.sql) — Private storage bucket `receipts` & RLS policies cho đồng bộ ảnh hóa đơn.
4. [`supabase/leaderboard_schema.sql`](supabase/leaderboard_schema.sql) — Bảng `leaderboard_profiles` & hàm cập nhật bảng xếp hạng tiết kiệm.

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
- [x] **Phase 6.1:** Dọn tài nguyên & code legacy thừa, điền `support_email`, đồng bộ 1:1 EN/VI `strings.xml`, archive tài liệu cũ & chuẩn hóa `README.md`.
- [ ] **Phase 6.2:** Hoàn thiện **Hệ thống Kết bạn 2 chiều thật trên Supabase** (`supabase/friendships_schema.sql`, gỡ mock leaderboard pool & `KEY_FRIEND_HANDLES`).
- [ ] **Phase 6.3:** UI/UX Audit, Empty/Loading/Error states, Responsive màn `360dp`, Accessibility (`contentDescription` Anh/Việt).
- [ ] **Phase 6.4:** Chạy lại USB Benchmark cho model v2, thiết lập **GitHub Actions CI** và QA End-to-End trước bảo vệ cuối kỳ.
