# PowerShell 5.1 script: 1-command USB on-device TFLite benchmark & APK/RAM profiler
$ErrorActionPreference = "Stop"

$mlDir = Split-Path -Parent $PSScriptRoot
$repoRoot = Split-Path -Parent $mlDir
$androidRoot = Join-Path $repoRoot "ExpenseTrackerApp"
$outputReport = Join-Path $mlDir "reports\usb_device_benchmark_output.txt"
$apkPath = Join-Path $androidRoot "app\build\outputs\apk\debug\app-debug.apk"
$appPackage = "com.example.expensetracker"

function Resolve-AdbPath {
    $cmd = Get-Command "adb" -ErrorAction SilentlyContinue
    if ($null -ne $cmd) {
        return $cmd.Source
    }
    $candidates = @()
    if ($env:ANDROID_HOME) {
        $candidates += (Join-Path $env:ANDROID_HOME "platform-tools\adb.exe")
    }
    if ($env:ANDROID_SDK_ROOT) {
        $candidates += (Join-Path $env:ANDROID_SDK_ROOT "platform-tools\adb.exe")
    }
    if ($env:LOCALAPPDATA) {
        $candidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe")
    }
    foreach ($candidate in $candidates) {
        if (Test-Path $candidate) {
            return $candidate
        }
    }
    return $null
}

$adb = Resolve-AdbPath
if ($null -eq $adb) {
    Write-Error "Khong tim thay adb.exe trong PATH hoac Android SDK platform-tools. Hay cai Android SDK Platform-Tools truoc."
    exit 1
}

Write-Host "[1/5] Kiem tra thiet bi Android qua USB ($adb)..." -ForegroundColor Cyan
$devicesRaw = & $adb devices
$connectedDevices = @()
foreach ($line in $devicesRaw) {
    if ($line -match "^([^\s]+)\s+device$") {
        $connectedDevices += $Matches[1]
    }
}

if ($connectedDevices.Count -eq 0) {
    Write-Host ($devicesRaw -join "`n") -ForegroundColor Yellow
    Write-Error "Chua thay dien thoai nao o trang thai 'device'. Hay bat USB Debugging va bam 'Allow USB debugging' tren dien thoai."
    exit 1
}

Write-Host "Da ket noi thiet bi: $($connectedDevices -join ', ')" -ForegroundColor Green

$manufacturer = (& $adb shell getprop ro.product.manufacturer).Trim()
$model = (& $adb shell getprop ro.product.model).Trim()
$androidVer = (& $adb shell getprop ro.build.version.release).Trim()
$apiLevel = (& $adb shell getprop ro.build.version.sdk).Trim()
$primaryAbi = (& $adb shell getprop ro.product.cpu.abi).Trim()

Write-Host "[2/5] Xoa logcat cu & chay cai APK + TFLite Instrumented Benchmark Test..." -ForegroundColor Cyan
& $adb logcat -c

Push-Location $androidRoot
try {
    & .\gradlew.bat :app:installDebug :core:ml:connectedDebugAndroidTest
    $gradleExit = $LASTEXITCODE
}
finally {
    Pop-Location
}

if ($gradleExit -ne 0) {
    Write-Error "Gradle :app:installDebug :core:ml:connectedDebugAndroidTest that bai (exit code $gradleExit)."
    exit $gradleExit
}

Write-Host "[3/5] Thu thap log benchmark ML_BENCHMARK tu thiet bi..." -ForegroundColor Cyan
$mlBenchmarkLog = & $adb logcat -d -s ML_BENCHMARK:I

Write-Host "[4/5] Khoi chay app ngan de do RAM thuc te (dumpsys meminfo)..." -ForegroundColor Cyan
& $adb shell monkey -p $appPackage -c android.intent.category.LAUNCHER 1 | Out-Null
Start-Sleep -Seconds 3
$memInfoLines = & $adb shell dumpsys meminfo $appPackage | Select-String "TOTAL PSS|TOTAL RSS|Native Heap|Dalvik Heap|Views:"

Write-Host "[5/5] Do kich thuoc APK & tong hop bao cao..." -ForegroundColor Cyan
$apkDetails = @()
if (Test-Path $apkPath) {
    $apkSize = (Get-Item $apkPath).Length
    $apkMb = [Math]::Round($apkSize / 1MB, 2)
    $apkDetails += "app-debug.apk (Universal 4-ABI): $apkSize bytes ($apkMb MB)"
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($apkPath)
    $entries = $zip.Entries | Where-Object {
        $_.FullName -like "*tflite*" -or $_.FullName -like "*intent_vocab*" -or $_.FullName -like "*anomaly_scaler*" -or $_.FullName -like "*libtensorflowlite*"
    }
    foreach ($entry in $entries) {
        $kb = [Math]::Round($entry.Length / 1KB, 2)
        $apkDetails += "  - $($entry.FullName): $($entry.Length) bytes ($kb KB, compressed=$($entry.CompressedLength))"
    }
    $zip.Dispose()
} else {
    $apkDetails += "Khong tim thay $apkPath"
}

$lines = @()
$lines += "=================================================================="
$lines += "EXPENSE TRACKER - USB ON-DEVICE TFLITE BENCHMARK REPORT"
$lines += "Generated at: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
$lines += "Device: $manufacturer $model | Android $androidVer (API $apiLevel) | Primary ABI: $primaryAbi"
$lines += "Serial: $($connectedDevices -join ', ')"
$lines += "=================================================================="
$lines += ""
$lines += "[A] TFLite Instrumented Benchmark Log (ML_BENCHMARK):"
$lines += $mlBenchmarkLog
$lines += ""
$lines += "[B] App Memory Snapshot (dumpsys meminfo $appPackage):"
if ($null -ne $memInfoLines) {
    $lines += ($memInfoLines | ForEach-Object { $_.ToString() })
} else {
    $lines += "  (Khong lay duoc dumpsys meminfo)"
}
$lines += ""
$lines += "[C] APK & Asset Breakdown:"
$lines += $apkDetails

$lines | Out-File -FilePath $outputReport -Encoding UTF8
Write-Host "Hoan tat! Ket qua da luu tai: $outputReport" -ForegroundColor Green
Get-Content $outputReport
