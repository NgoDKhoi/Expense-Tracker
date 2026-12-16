# Phase 5 Machine Learning Workspace (`ml/`)

Thư mục lưu trữ dataset, hai **Jupyter Notebook chuẩn 6 bước ML Engineering** (tự động nhận diện chạy trên **Kaggle Notebooks**, **Google Colab**, hoặc **Local**), cùng đầu ra mô hình `.tflite`, JSON tham số và biểu đồ 300 DPI phục vụ báo cáo đồ án.

## Cấu trúc Thư mục

```text
ml/
├── scripts/
│   ├── build_intent_dataset_v2.py        # Bộ sinh Dataset Intent NLU v2 (3.063 câu sạch, 9 intent)
│   ├── build_intent_dataset_v3.py        # Bộ sinh Dataset Intent NLU v3 (6.045 câu thực chiến, 10 intent + QUERY_LOANS)
│   ├── build_spending_dataset_v2.py      # Bộ sinh Dataset Spending Anomaly v2 (6.500 dòng + contextual)
│   ├── sync_kaggle_artifacts.ps1         # Script 1 lệnh giải nén ZIP từ Kaggle & chạy Parity Tests
│   └── run_usb_benchmark.ps1             # Script đo benchmark TFLite trên máy Android qua ADB
├── intent_nlu/
│   ├── dataset_intent_vi.csv             # 6.045 câu tiếng Việt sạch (10 intent x 5 styles + câu ngắn Messenger + hard-negatives)
│   └── intent_training.ipynb             # Model 1: 3-Branch Multi-scale Conv1D (k=1,2,3) + Label Smoothing + Hard Unseen 100 câu
├── anomaly_autoencoder/
│   ├── dataset_spending.csv              # 6.500 giao dịch (5.400 normal + point_extreme + contextual_multivariate)
│   └── anomaly_training.ipynb            # Model 2: Denoising Autoencoder (7->24->8->3->8->24->7) + XAI
├── artifacts/                            # Nhận *.tflite, *.json & *_parity_test_cases.json sau khi train
└── reports/                              # Nhận biểu đồ 300 DPI (*.png) & *_metrics.json sau khi train
```

---

## Cách 1 — Chạy & Publish Portfolio trên Kaggle *(Khuyên dùng cho Slide & CV)*

Hai notebook tự ưu tiên quét `/kaggle/input/**` trước nên **chạy offline 100%** khi gắn Kaggle Dataset, đồng thời tự nạp thêm dataset phụ (*UIT-VSFC* cho `OUT_OF_SCOPE` hoặc *Personal Finance / Daily Transactions* để đối chiếu phân phối) nếu bạn gắn thêm trên Kaggle.

1. **Cập nhật Kaggle Dataset:**
   - Sinh dữ liệu mới bằng `python ml/scripts/build_intent_dataset_v3.py` và upload 2 file lên Kaggle Dataset (`expense-tracker-vietnamese-ml-datasets`):
     - `ml/intent_nlu/dataset_intent_vi.csv` (v3: `6,045` mẫu, `10` intents gồm `QUERY_LOANS`)
     - `ml/anomaly_autoencoder/dataset_spending.csv`
   - *(Tùy chọn)* Gắn thêm 1 dataset *UIT-VSFC* (cho Model 1) hoặc *Daily/Personal Finance* (cho Model 2) — notebook tự phát hiện ở `/kaggle/input/**`.
2. **Import & Chạy từng Notebook:**
   - Import `ml/intent_nlu/intent_training.ipynb` & `ml/anomaly_autoencoder/anomaly_training.ipynb`.
   - Bấm **Save Version → Save & Run All (Commit)**.
   - Kiểm tra phần **Dataset Fingerprint (`SHA-256[:16]`)** ở log Bước 1 khớp giữa Kaggle và repo.
3. **Lấy Artifacts từ Kaggle:**
   - Mở tab **Output** của *Saved Version* → tải `outputs/intent_nlu_artifacts.zip` và `outputs/anomaly_autoencoder_artifacts.zip` vào `Downloads` (hoặc đặt vào `ml/`).

---

## Cách 2 — Chạy nhanh 1-Click trên Google Colab

1. Đảm bảo đã `git push` dataset mới nhất lên GitHub nhánh `main` (vì notebook sẽ tự tải CSV từ `raw.githubusercontent.com`).
2. Mở [intent_training.ipynb](./intent_nlu/intent_training.ipynb) hoặc [anomaly_training.ipynb](./anomaly_autoencoder/anomaly_training.ipynb) bằng Google Colab.
3. Nhấn **Runtime → Run all** (`Ctrl + F9`).
4. Khi chạy xong Bước 6, trình duyệt tự tải về `intent_nlu_artifacts.zip` và `anomaly_autoencoder_artifacts.zip`.

---

## Đồng bộ 1 Lệnh về Android & Kiểm chứng Parity Tests

Chạy từ thư mục gốc repository:

```powershell
powershell -ExecutionPolicy Bypass -File .\ml\scripts\sync_kaggle_artifacts.ps1
```

Script tự động giải nén 2 file ZIP mới nhất vào `ml/artifacts/` & `ml/reports/`, copy 4 runtime assets sang `ExpenseTrackerApp/core/ml/src/main/assets/`, copy 4 file config/parity sang `ExpenseTrackerApp/core/ml/src/test/resources/`, in tóm tắt Metric v2 (*Hard Unseen* & *Contextual Multivariate*) và chạy `.\gradlew.bat :core:ml:testDebugUnitTest :core:domain:testDebugUnitTest` để xác nhận parity 100%.

> Để đo benchmark tốc độ thật trên điện thoại Android qua USB: xem `ml/scripts/run_usb_benchmark.ps1`.
