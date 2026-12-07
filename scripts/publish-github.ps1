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

# Extract latest version bullet items from CHANGELOG.md (UTF-8)
$changelogPath = Join-Path $projDir "CHANGELOG.md"
$bullets = New-Object System.Collections.Generic.List[string]
if (Test-Path $changelogPath) {
    $lines = [System.IO.File]::ReadAllLines($changelogPath, [System.Text.Encoding]::UTF8)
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
    $bullets.Add("Flow115 $tag (build $vc) release")
}

$sha256 = (Get-FileHash -Path $apkPath -Algorithm SHA256).Hash.ToLowerInvariant()
$sizeBytes = (Get-Item $apkPath).Length
$sizeMb = [math]::Round($sizeBytes / 1MB, 2)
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
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($latestJsonPath, $manifestJson, $utf8NoBom)

$notesPath = Join-Path $releaseOutDir "release-notes.md"
$noteLines = New-Object System.Collections.Generic.List[string]
$noteLines.Add("## Flow115 $tag (build $vc)")
$noteLines.Add("")
foreach ($b in $bullets) {
    $noteLines.Add("- $b")
}
$noteLines.Add("")
$noteLines.Add("- **APK**: ``$apkName`` ($sizeMb MB)")
$noteLines.Add("- **SHA-256**: ``$sha256``")
$noteLines.Add("- **Update**: Fixed signing certificate for seamless in-place upgrade")
[System.IO.File]::WriteAllText($notesPath, ($noteLines -join "`n"), $utf8NoBom)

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
