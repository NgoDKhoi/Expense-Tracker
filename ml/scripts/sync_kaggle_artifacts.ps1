<#
.SYNOPSIS
    Sync Kaggle/Colab ML training output ZIPs into ml/ and Android :core:ml assets/resources,
    then run Gradle ML & Domain parity unit tests.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\ml\scripts\sync_kaggle_artifacts.ps1
    powershell -ExecutionPolicy Bypass -File .\ml\scripts\sync_kaggle_artifacts.ps1 -IntentZip ~\Downloads\intent_nlu_artifacts.zip -AnomalyZip ~\Downloads\anomaly_autoencoder_artifacts.zip
#>
[CmdletBinding()]
param(
    [string]$IntentZip = "",
    [string]$AnomalyZip = "",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$MlDir = Join-Path $RepoRoot "ml"
$ArtifactsDir = Join-Path $MlDir "artifacts"
$ReportsDir = Join-Path $MlDir "reports"
$AndroidRoot = Join-Path $RepoRoot "ExpenseTrackerApp"
$AssetsDir = Join-Path $AndroidRoot "core\ml\src\main\assets"
$TestResDir = Join-Path $AndroidRoot "core\ml\src\test\resources"

New-Item -ItemType Directory -Force -Path $ArtifactsDir, $ReportsDir, $AssetsDir, $TestResDir | Out-Null

function Resolve-LatestZip {
    param([string]$ExplicitPath, [string]$Pattern)
    if ($ExplicitPath) {
        if (-not (Test-Path $ExplicitPath)) {
            throw "Khong tim thay file ZIP: $ExplicitPath"
        }
        return (Resolve-Path $ExplicitPath).Path
    }
    $searchDirs = @($MlDir, $RepoRoot, (Join-Path $env:USERPROFILE "Downloads")) | Where-Object { $_ -and (Test-Path $_) }
    $candidates = @()
    foreach ($dir in $searchDirs) {
        $candidates += Get-ChildItem -Path $dir -Filter $Pattern -File -ErrorAction SilentlyContinue
    }
    if ($candidates.Count -eq 0) {
        return ""
    }
    return ($candidates | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
}

function Unpack-OutputZip {
    param([string]$ZipPath)
    $tmpDir = Join-Path $MlDir (".tmp_sync_" + [Guid]::NewGuid().ToString("N").Substring(0, 8))
    try {
        Write-Host "Extracting: $ZipPath" -ForegroundColor Cyan
        Expand-Archive -Path $ZipPath -DestinationPath $tmpDir -Force
        $subArtifacts = Join-Path $tmpDir "artifacts"
        $subReports = Join-Path $tmpDir "reports"
        if (Test-Path $subArtifacts) {
            Get-ChildItem -Path $subArtifacts -File | Copy-Item -Destination $ArtifactsDir -Force
        }
        if (Test-Path $subReports) {
            Get-ChildItem -Path $subReports -File | Copy-Item -Destination $ReportsDir -Force
        }
        # Fallback if files were packed at archive root
        Get-ChildItem -Path $tmpDir -File | ForEach-Object {
            if ($_.Extension -in ".tflite", ".json") {
                Copy-Item $_.FullName -Destination $ArtifactsDir -Force
            } elseif ($_.Extension -eq ".png") {
                Copy-Item $_.FullName -Destination $ReportsDir -Force
            }
        }
    } finally {
        if (Test-Path $tmpDir) {
            Remove-Item -Path $tmpDir -Recurse -Force -ErrorAction SilentlyContinue
        }
    }
}

$hasExplicit = [bool]$IntentZip -or [bool]$AnomalyZip
$resolvedIntent = if ($hasExplicit -and -not $IntentZip) { "" } else { Resolve-LatestZip -ExplicitPath $IntentZip -Pattern "*intent_nlu_artifacts*.zip" }
$resolvedAnomaly = if ($hasExplicit -and -not $AnomalyZip) { "" } else { Resolve-LatestZip -ExplicitPath $AnomalyZip -Pattern "*anomaly_autoencoder_artifacts*.zip" }

if (-not $resolvedIntent -and -not $resolvedAnomaly) {
    throw "Khong tim thay intent_nlu_artifacts.zip hoac anomaly_autoencoder_artifacts.zip trong ml/, repo root hoac Downloads."
}

if ($resolvedIntent) { Unpack-OutputZip -ZipPath $resolvedIntent }
if ($resolvedAnomaly) { Unpack-OutputZip -ZipPath $resolvedAnomaly }

$runtimeAssets = @(
    "intent_classifier.tflite",
    "intent_vocab.json",
    "anomaly_autoencoder.tflite",
    "anomaly_scaler.json"
)
foreach ($file in $runtimeAssets) {
    $src = Join-Path $ArtifactsDir $file
    if (Test-Path $src) {
        Copy-Item -Path $src -Destination (Join-Path $AssetsDir $file) -Force
        Write-Host "  [asset] $file" -ForegroundColor Green
    } else {
        Write-Warning "Thieu file runtime asset: $src"
    }
}

$testResources = @(
    "intent_vocab.json",
    "intent_parity_test_cases.json",
    "anomaly_scaler.json",
    "anomaly_parity_test_cases.json"
)
foreach ($file in $testResources) {
    $src = Join-Path $ArtifactsDir $file
    if (Test-Path $src) {
        Copy-Item -Path $src -Destination (Join-Path $TestResDir $file) -Force
        Write-Host "  [test]  $file" -ForegroundColor Green
    } else {
        Write-Warning "Thieu file test resource: $src"
    }
}

$intentMetrics = Join-Path $ReportsDir "intent_metrics.json"
if (Test-Path $intentMetrics) {
    $im = Get-Content $intentMetrics -Raw -Encoding UTF8 | ConvertFrom-Json
    Write-Host "`n--- Intent NLU Summary ---" -ForegroundColor Yellow
    Write-Host ("Group Test : Rule F1={0} | TF-IDF F1={1} | Conv1D F1={2} | Size={3} KB" -f `
        $im.baselines.rule_based.macro_f1, $im.baselines.tfidf_logreg.macro_f1, $im.tflite_conv1d.macro_f1, $im.model_size_kb)
    if ($im.hard_unseen_eval) {
        Write-Host ("Hard Unseen: Rule F1={0} | TF-IDF F1={1} | Conv1D F1={2}" -f `
            $im.hard_unseen_eval.rule_based.macro_f1, $im.hard_unseen_eval.tfidf_logreg.macro_f1, $im.hard_unseen_eval.tflite_conv1d.macro_f1)
    }
}

$anomalyMetrics = Join-Path $ReportsDir "anomaly_metrics.json"
if (Test-Path $anomalyMetrics) {
    $am = Get-Content $anomalyMetrics -Raw -Encoding UTF8 | ConvertFrom-Json
    Write-Host "`n--- Anomaly Autoencoder Summary ---" -ForegroundColor Yellow
    Write-Host ("Overall    : L2-Z F1={0} (AUC={1}) | AE F1={2} (AUC={3}) | Size={4} KB" -f `
        $am.baseline_zscore.f1, $am.baseline_zscore.roc_auc, $am.autoencoder.f1, $am.autoencoder.roc_auc, $am.model_size_kb)
    if ($am.contextual_multivariate_eval) {
        Write-Host ("Contextual : 1D-Z F1={0} (AUC={1}) | L2-Z F1={2} (AUC={3}) | AE F1={4} (AUC={5})" -f `
            $am.contextual_multivariate_eval.'1d_max_zscore'.f1, $am.contextual_multivariate_eval.'1d_max_zscore'.roc_auc, `
            $am.contextual_multivariate_eval.l2_zscore.f1, $am.contextual_multivariate_eval.l2_zscore.roc_auc, `
            $am.contextual_multivariate_eval.autoencoder.f1, $am.contextual_multivariate_eval.autoencoder.roc_auc)
    }
}

if (-not $SkipTests) {
    Write-Host "`nRunning Gradle parity & domain tests..." -ForegroundColor Cyan
    Push-Location $AndroidRoot
    try {
        & .\gradlew.bat :core:ml:testDebugUnitTest :core:domain:testDebugUnitTest
        if ($LASTEXITCODE -ne 0) {
            throw "Gradle tests failed with exit code $LASTEXITCODE"
        }
    } finally {
        Pop-Location
    }
}
