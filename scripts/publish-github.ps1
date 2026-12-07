param(
    [string]$Repo = "BINGERY111/Flow115",
    [string]$CommitMessage = ""
)

$ErrorActionPreference = "Stop"

$projDir = Split-Path -Parent $PSScriptRoot
$ghExe = "C:\Program Files\GitHub CLI\gh.exe"
if (-not (Test-Path $ghExe)) {
    throw "GitHub CLI not found at $ghExe"
}

$gradleFile = Join-Path $projDir "app\build.gradle.kts"
$gradleText = Get-Content $gradleFile -Raw
$vc = ([regex]::Match($gradleText, 'versionCode\s*=\s*(\d+)')).Groups[1].Value
$vn = ([regex]::Match($gradleText, 'versionName\s*=\s*"([^"]+)"')).Groups[1].Value
if (-not $vc -or -not $vn) {
    throw "Cannot parse versionCode/versionName from app/build.gradle.kts"
}

$tag = "v$vn"
$apkName = "Flow115-v$vn-build$vc.apk"
$apkPath = Join-Path $projDir "app\build\outputs\apk\release\$apkName"
if (-not (Test-Path $apkPath)) {
    throw "Verified APK not found: $apkPath. Run scripts/release-build.ps1 first."
}

# Extract latest version bullet items from CHANGELOG.md
$changelogPath = Join-Path $projDir "CHANGELOG.md"
$bullets = New-Object System.Collections.Generic.List[string]
if (Test-Path $changelogPath) {
    $lines = Get-Content $changelogPath -Encoding UTF8
    $inSection = $false
    foreach ($line in $lines) {
        if ($line -match "^##\s+v$([regex]::Escape($vn))\b") {
            $inSection = $true
            continue
        }
        if ($inSection -and $line -match '^##\s+') {
            break
        }
        if ($inSection -and $line -match '^\s*-\s+(.+)$') {
            $clean = $Matches[1] -replace '\*\*', ''
            $bullets.Add($clean.Trim())
        }
    }
}
if ($bullets.Count -eq 0) {
    $bullets.Add("Flow115 $tag (build $vc) 常规优化与稳定性提升")
}

$sha256 = (Get-FileHash -Path $apkPath -Algorithm SHA256).Hash.ToLowerInvariant()
$sizeBytes = (Get-Item $apkPath).Length
$publishedAt = (Get-Date).ToString("yyyy-MM-dd HH:mm")
$apkUrl = "https://github.com/$Repo/releases/download/$tag/$apkName"

$releaseOutDir = Join-Path $projDir "release-out"
New-Item -ItemType Directory -Force -Path $releaseOutDir | Out-Null
$latestJsonPath = Join-Path $releaseOutDir "latest.json"

$manifestObj = [ordered]@{
    versionCode = [int]$vc
    versionName = $vn
    apkUrl      = $apkUrl
    sha256      = $sha256
    sizeBytes   = [long]$sizeBytes
    publishedAt = $publishedAt
    changelog   = $bullets.ToArray()
}
$manifestJson = $manifestObj | ConvertTo-Json -Depth 4
[System.IO.File]::WriteAllText($latestJsonPath, $manifestJson, (New-Object System.Text.UTF8Encoding($false)))

$notesPath = Join-Path $releaseOutDir "release-notes.md"
$notesText = @(
    "## Flow115 $tag (build $vc)",
    "",
    ($bullets | ForEach-Object { "- $_" }),
    "",
    "- **APK**: ``$apkName`` ($([math]::Round($sizeBytes / 1MB, 2)) MB)",
    "- **SHA-256**: ``$sha256``",
    "- **签名策略**: 固定发布证书，支持直接覆盖升级（保留登录与设置）"
) -join "`n"
[System.IO.File]::WriteAllText($notesPath, $notesText, (New-Object System.Text.UTF8Encoding($false)))

Push-Location $projDir
try {
    $ErrorActionPreference = "Continue"
    $env:HOME = $env:USERPROFILE
    & $ghExe auth setup-git 2>&1 | Out-Null

    $status = git status --porcelain
    if ($status) {
        git add -A
        $msg = if ($CommitMessage) { $CommitMessage } else { "release: Flow115 $tag (build $vc)" }
        git commit -m $msg
    }
    git push -u origin main
    if ($LASTEXITCODE -ne 0) {
        throw "git push failed with exit code $LASTEXITCODE"
    }

    # Check if release tag already exists
    & $ghExe release view $tag --repo $Repo *> $null
    if ($LASTEXITCODE -eq 0) {
        & $ghExe release upload $tag $apkPath $latestJsonPath --repo $Repo --clobber
        & $ghExe release edit $tag --repo $Repo --notes-file $notesPath --title "Flow115 $tag (build $vc)"
    } else {
        & $ghExe release create $tag $apkPath $latestJsonPath --repo $Repo --title "Flow115 $tag (build $vc)" --notes-file $notesPath --latest
    }
    if ($LASTEXITCODE -ne 0) {
        throw "gh release publish failed with exit code $LASTEXITCODE"
    }

    Write-Output "PUBLISHED_RELEASE=https://github.com/$Repo/releases/tag/$tag"
    Write-Output "MANIFEST_URL=https://github.com/$Repo/releases/latest/download/latest.json"
    Write-Output "APK_URL=$apkUrl"
    Write-Output "APK_SHA256=$sha256"
} finally {
    Pop-Location
}
