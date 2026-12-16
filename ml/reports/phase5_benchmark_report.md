# Phase 5 — Báo cáo Thực nghiệm & Kịch bản Test Thiết bị thật (On-Device ML)

Báo cáo này tổng hợp số liệu huấn luyện trên Kaggle ([intent_metrics.json](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/intent_metrics.json), [anomaly_metrics.json](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/anomaly_metrics.json)), kích thước đóng gói thực tế từ `app-debug.apk`, công cụ benchmark 1 lệnh qua USB ([run_usb_benchmark.ps1](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/scripts/run_usb_benchmark.ps1)) và kịch bản kiểm thử thủ công trên điện thoại thật.

---

## 1. Kết quả Huấn luyện & Đánh giá 2 Mô hình (Kaggle)

### 1.1. Model 1 — Trợ lý Phân loại Ý định Tiếng Việt (`intent_classifier.tflite`)
- **Dataset:** `2,700` câu tiếng Việt (pha trộn văn phong chuẩn + GenZ/không dấu/viết tắt), chia Stratified `1,890` Train / `405` Val / `405` Test (vocab size = `725`, `max_len = 32`).
- **Kiến trúc:** `Embedding(725, 32)` → `Conv1D(64, kernel=3, relu)` → `GlobalMaxPooling1D` → `Dropout` → `Dense(32, relu)` → `Dense(9, softmax)` (`FP32`).

| Mô hình | Accuracy (Test) | Macro-F1 (Test) | Parity diff (Keras vs TFLite) | Kích thước `.tflite` |
| :--- | :---: | :---: | :---: | :---: |
| Baseline 1: Keyword Rule-based | 67.65% | 68.78% | — | — |
| Baseline 2: TF-IDF + Logistic Regression | 100.00% | 100.00% | — | — |
| **TFLite Conv1D (On-Device)** | **99.26%** | **99.26%** | **`3.6 × 10⁻⁷`** | **128.91 KB** |

### 1.2. Model 2 — Phát hiện Chi tiêu Bất thường (`anomaly_autoencoder.tflite`)
- **Dataset:** `5,615` giao dịch sau khử trùng (`3,371` Train Normal, `722` Val Normal, `723` Test Normal, `400` Test Anomaly), chuẩn hóa 7 đặc trưng (`log_amount`, `ratio_to_category_mean`, `ratio_to_daily_limit`, `hour_sin`, `hour_cos`, `is_weekend`, `same_day_tx_count_norm`), ngưỡng `threshold_mse_p95 = 0.418093`.
- **Kiến trúc Autoencoder + XAI:** `Input(7)` → `Dense(16, relu)` → `Dense(4, relu)` → `Dense(16, relu)` → `Dense(7, linear)` (`FP32`) kết hợp [SpendingFeatureExtractor.java](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ExpenseTrackerApp/core/ml/src/main/java/com/example/expensetracker/core/ml/SpendingFeatureExtractor.java) phân rã nguyên nhân (`LATE_NIGHT_SPEND`, `SPIKE_VS_CATEGORY`, `OVER_DAILY_LIMIT`, `BURST_FREQUENCY`) đạt **5/5** ca kiểm thử XAI chuẩn.

| Mô hình | ROC-AUC | Precision | Recall | F1-Score | Kích thước `.tflite` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| Baseline: Z-Score Thống kê | 0.9988 | 91.67% | 99.00% | 95.19% | — |
| **TFLite Autoencoder (On-Device)** | **0.9969** | **91.45%** | **99.00%** | **95.08%** | **4.36 KB** |

- **Độ lệch Keras vs TFLite (`max_mse_diff`):** `2.289 × 10⁻⁵`.
- **Biểu đồ trực quan:**
  - Intent NLU: [intent_eda.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/intent_eda.png) · [intent_training_curves.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/intent_training_curves.png) · [intent_baseline_comparison.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/intent_baseline_comparison.png) · [intent_confusion_matrix.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/intent_confusion_matrix.png)
  - Anomaly Autoencoder: [anomaly_eda.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/anomaly_eda.png) · [anomaly_training_curves.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/anomaly_training_curves.png) · [anomaly_mse_distribution.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/anomaly_mse_distribution.png) · [anomaly_roc_curve.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/anomaly_roc_curve.png) · [anomaly_confusion_matrix.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/anomaly_confusion_matrix.png) · [anomaly_baseline_comparison.png](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/anomaly_baseline_comparison.png)

---

## 2. Phân tích Dung lượng APK & Tài nguyên On-Device (`app-debug.apk`)

Số liệu kiểm tra trực tiếp từ cấu trúc ZIP của `ExpenseTrackerApp/app/build/outputs/apk/debug/app-debug.apk`:

| Thành phần | Dung lượng Raw | Trạng thái nén trong APK | Ghi chú |
| :--- | :---: | :---: | :--- |
| `assets/intent_classifier.tflite` | `132,000` bytes (`128.91 KB`) | `STORED` (không nén) | Nhờ `noCompress += "tflite"` |
| `assets/anomaly_autoencoder.tflite` | `4,468` bytes (`4.36 KB`) | `STORED` (không nén) | Nhờ `noCompress += "tflite"` |
| `assets/intent_vocab.json` | `12,901` bytes (`12.60 KB`) | `DEFLATED` (`4,889` bytes) | Vocab 725 từ + cấu hình |
| `assets/anomaly_scaler.json` | `780` bytes (`0.76 KB`) | `DEFLATED` (`401` bytes) | Scaler Z-score + Prior Mean |
| **Tổng Models + JSON Assets** | **`150,149` bytes (`146.63 KB`)** | — | **< 0.15 MB** |
| `lib/arm64-v8a/libtensorflowlite_jni.so` | `3,401,672` bytes (`3.24 MB`) | — | Nạp trên điện thoại 64-bit |
| `lib/armeabi-v7a/libtensorflowlite_jni.so` | `2,247,588` bytes (`2.14 MB`) | — | Nạp trên điện thoại 32-bit |
| **Tổng APK Debug Universal (4 ABI)** | **`24,938,934` bytes (`23.78 MB`)** | — | Bao gồm đủ `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |

---

## 3. Bảng Đối chiếu Local TFLite (USB Thiết bị thật) vs. Gemini 2.0 Flash Cloud

Số liệu On-Device được đo trực tiếp trên điện thoại qua USB (`run_usb_benchmark.ps1` → [usb_device_benchmark_output.txt](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ml/reports/usb_device_benchmark_output.txt)):

| Tiêu chí so sánh | Local TFLite (Intent + Autoencoder) | Gemini 2.0 Flash (Cloud API) |
| :--- | :---: | :---: |
| **Thiết bị thử nghiệm** | `Samsung SM-A225F` (Android 13, API 33, `arm64-v8a`) | Qua HTTPS Internet |
| **Hoạt động Offline (100% không mạng)** | Có (100% On-device) | Không |
| **Cold-Start Load Model (lần đầu)** | Intent: `42.81 ms` · Anomaly: `6.68 ms` | Phụ thuộc TLS handshake |
| **Độ trễ 100 lượt (`avg` / `p95`)** | Intent: `0.441 ms` / `0.555 ms` (`0.306–0.695 ms`)<br>Anomaly: `0.186 ms` / `0.241 ms` (`0.130–0.277 ms`) | 500 – 2,000 ms (tùy mạng) |
| **Độ chính xác số liệu Room DB** | 100% (truy vấn trực tiếp SQLite) | Cần ép Context Prompt |
| **Chi phí & Rủi ro hết Quota API** | 0 VNĐ / Không giới hạn | Phụ thuộc Quota Key & Mạng |
| **Dung lượng Models + Assets** | `146.63 KB` (+`3.24 MB` `.so` trên `arm64-v8a`) | `0 KB` trên máy |
| **RAM khi chạy (`JVM_HEAP` / `TOTAL PSS`)** | JVM Heap load delta: `+143 KB` (`10,497 → 10,640 KB`)<br>App `TOTAL PSS`: `109,629 KB` (`~107.1 MB`) | Chỉ tốn buffer HTTP JSON |

---

## 4. Hướng dẫn Chạy Benchmark Tự động 1 Lệnh qua USB

1. Trên điện thoại Android: vào **Cài đặt → Giới thiệu điện thoại → chạm 7 lần vào Số bản dựng (Build number)** để bật Tùy chọn nhà phát triển.
2. Vào **Tùy chọn nhà phát triển → bật Gỡ lỗi USB (USB Debugging)**.
3. Cắm cáp USB vào máy tính, bấm **Cho phép (Allow USB debugging)** khi hộp thoại hiện trên điện thoại.
4. Tại thư mục gốc repo `Expense-Tracker`, chạy duy nhất 1 lệnh PowerShell:

```powershell
powershell -ExecutionPolicy Bypass -File .\ml\scripts\run_usb_benchmark.ps1
```

Script sẽ tự động: kiểm tra `adb`, cài `app-debug.apk`, chạy [TFLiteOnDeviceBenchmarkTest.java](file:///c:/Users/khoi1/MyRepo/Expense-Tracker/ExpenseTrackerApp/core/ml/src/androidTest/java/com/example/expensetracker/core/ml/TFLiteOnDeviceBenchmarkTest.java) ngay trên chip điện thoại (kiểm chứng parity Keras↔TFLite, 9/9 intents, 5/5 XAI reasons và benchmark 100 lượt), lấy `dumpsys meminfo` và lưu kết quả vào `ml/reports/usb_device_benchmark_output.txt`.

---

## 5. Kịch bản Test tay trên Điện thoại Thật (6 Ca kiểm thử End-to-End)

1. **Ca 1 — Chế độ Máy bay (Airplane Mode — 100% Offline):**
   - Bật Chế độ máy bay trên điện thoại → mở bong bóng Heo AI (`AiAssistantFragment`).
   - Hỏi lần lượt: *"Hôm nay tiêu bao nhiêu rồi?"*, *"tra sua thang nay het bn"*, *"Ví còn thở nổi không?"*, *"Tháng này sắp ăn mì tôm chưa?"* và bấm 2 chip mới **`🚨 Bất thường`**, **`🔮 Dự báo tháng`**.
   - **Kỳ vọng:** Trả lời tức thì với badge **`⚡ Local TFLite • <ms>ms • <conf>%`**, mọi con số trùng khớp số liệu thật trên Dashboard.
2. **Ca 2 — Đồng bộ 3 Tính cách `PiggyTone` (`GenZ` | `Gắt` | `Chuẩn`):**
   - Đổi qua lại 3 nút trên thanh `ll_ai_tone_bar` dưới header chat → hỏi lại 1 câu bất kỳ, mở thanh Heo thu gọn ở header xem Speech Bubble và thoát ra Dashboard xem thẻ **`⚡ Phân tích AI Offline` (`card_ai_insights`)**.
   - **Kỳ vọng:** Văn phong đồng bộ lập tức trên cả Chat, Speech Bubble Heo và câu nhận xét Dashboard.
3. **Ca 3 — Kiểm chứng Quota Guard (`LOCAL_ONLY` mặc định):**
   - Khi đang có Wi-Fi/4G, gõ câu ngoài phạm vi tài chính (ví dụ: *"Thời tiết Sài Gòn hôm nay thế nào?"*).
   - **Kỳ vọng:** Badge trả về là **`🐷 Offline`** (tuyệt đối không gọi Gemini dù đã có API Key). Chạm pill **`⚡ Local AI`** bên phải thanh tone để thấy Toast hướng dẫn vào Cài đặt.
4. **Ca 4 — Bật `Hybrid` / `Gemini Cloud` trong Cài đặt (`AccountFragment`):**
   - Bấm vào Avatar/Cài đặt → nhóm **Chi tiêu (`Spending`)** → dòng **`Chế độ trợ lý AI`** → chọn **`Hybrid (Local + Gemini)`**.
   - Quay lại Chat, pill đổi thành **`🔄 Hybrid`**; hỏi lại *"Thời tiết Sài Gòn hôm nay thế nào?"* → nếu `local.properties` có `GEMINI_API_KEY` hợp lệ và có mạng, Heo trả lời qua **`☁️ Gemini Cloud • <ms>ms`** theo đúng giọng `PiggyTone` đang chọn. (Nhớ chuyển lại **`Local TFLite (Mặc định)`** sau khi test để tiết kiệm quota).
5. **Ca 5 — Cold-Start (`< 5` GD) → Cá nhân hóa (`>= 5` GD) & Quy đổi Tiền tệ:**
   - Khi mới có 1–4 giao dịch chi tiêu: thẻ `card_ai_insights` trên Dashboard hiện badge **`Chuẩn chung (<5 GD)`**.
   - Thêm đủ từ 5 giao dịch chi tiêu trở lên: badge tự chuyển sang **`Đã cá nhân hóa`**.
   - Đổi đơn vị tiền tệ sang `$` hoặc `€` trong `AccountFragment`: dòng **Dự báo cuối tháng** trên `card_ai_insights` tự quy đổi theo tỷ giá.
6. **Ca 6 — Autoencoder XAI Bất thường (`LATE_NIGHT_SPEND` / `OVER_DAILY_LIMIT`):**
   - Tạo 1 giao dịch chi tiêu số tiền lớn vượt hạn mức ngày (hoặc chỉnh giờ giao dịch vào 2 giờ sáng) → kiểm tra `card_ai_insights` hiện badge **`⚠️ <Score>/100 • <Lý do XAI>`** kèm câu cà khịa đúng ngữ cảnh.
