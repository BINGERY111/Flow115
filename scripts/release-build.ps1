param(
    [string]$ExpectedSha256 = "dddffbac49d8640de2d9b7ec3c2f70a63d4339a42b803b3315c46ef0b3a43ffe"
)

$ErrorActionPreference = "Stop"

$projDir = Split-Path -Parent $PSScriptRoot
$gradleFile = Join-Path $projDir "app\build.gradle.kts"
$content = Get-Content $gradleFile -Raw

$vcMatch = [regex]::Match($content, 'versionCode\s*=\s*(\d+)')
$vnMatch = [regex]::Match($content, 'versionName\s*=\s*"([^"]+)"')
if (-not $vcMatch.Success -or -not $vnMatch.Success) {
    throw "Failed to parse versionCode/versionName from app/build.gradle.kts"
}
$versionCode = $vcMatch.Groups[1].Value
$versionName = $vnMatch.Groups[1].Value
Write-Output "Building Flow115 v$versionName (build $versionCode)..."

$sdkPath = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_HOME = $sdkPath
$env:JAVA_HOME = "C:\Program Files\Java\jdk-22"

$reg = Get-ItemProperty -Path "HKCU:\Software\Microsoft\Windows\CurrentVersion\Internet Settings" -ErrorAction SilentlyContinue
if ($reg.ProxyEnable -eq 1 -and $reg.ProxyServer) {
    $rawProxy = ($reg.ProxyServer -replace '^https?://', '').TrimEnd('/')
    $parts = $rawProxy.Split(":")
    if ($parts.Length -eq 2) {
        $env:JAVA_TOOL_OPTIONS = "-Dhttp.proxyHost=$($parts[0]) -Dhttp.proxyPort=$($parts[1]) -Dhttps.proxyHost=$($parts[0]) -Dhttps.proxyPort=$($parts[1])"
    }
}

Push-Location $projDir
try {
    $ErrorActionPreference = "Continue"
    & cmd /c "gradlew.bat compileDebugUnitTestKotlin assembleRelease --no-daemon --console=plain"
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle build failed with exit code $LASTEXITCODE"
    }

    # Clear proxy JAVA_TOOL_OPTIONS for local JVM tests and apksigner so stderr stays clean
    $env:JAVA_TOOL_OPTIONS = $null

    # Execute compiled JUnit tests directly via JVM (avoids non-ASCII Windows Gradle worker path issue)
    $junitJar = (Get-ChildItem "$env:USERPROFILE\.gradle\caches" -Recurse -Filter "junit-4.13.2.jar" | Select-Object -First 1).FullName
    $hamcrestJar = (Get-ChildItem "$env:USERPROFILE\.gradle\caches" -Recurse -Filter "hamcrest-core-1.3.jar" | Select-Object -First 1).FullName
    $kotlinStdlib = (Get-ChildItem "$env:USERPROFILE\.gradle\caches" -Recurse -Filter "kotlin-stdlib-2.1.0.jar" | Select-Object -First 1).FullName
    $gsonJar = (Get-ChildItem "$env:USERPROFILE\.gradle\caches" -Recurse -Filter "gson-2.11.0.jar" | Select-Object -First 1).FullName
    $cp = "$projDir\app\build\tmp\kotlin-classes\debugUnitTest;$projDir\app\build\tmp\kotlin-classes\debug;$junitJar;$hamcrestJar;$kotlinStdlib;$gsonJar"

    Write-Output "Running JUnit tests..."
    & cmd /c "`"C:\Program Files\Java\jdk-22\bin\java.exe`" -cp `"$cp`" org.junit.runner.JUnitCore com.flow115.app.M115CryptoTest com.flow115.app.VideoModelTest"
    if ($LASTEXITCODE -ne 0) {
        throw "Unit tests failed with exit code $LASTEXITCODE"
    }

    $rawApk = Join-Path $projDir "app\build\outputs\apk\release\app-release.apk"
    $outApk = Join-Path $projDir "app\build\outputs\apk\release\Flow115-v$versionName-build$versionCode.apk"
    Copy-Item $rawApk $outApk -Force

    $apksigner = Join-Path $sdkPath "build-tools\35.0.0\apksigner.bat"
    $sigOutput = & cmd /c "`"$apksigner`" verify --print-certs `"$outApk`"" 2>&1 | Out-String
    Write-Output $sigOutput
    if ($LASTEXITCODE -ne 0 -or $sigOutput -notmatch $ExpectedSha256) {
        throw "APK certificate SHA-256 mismatch! Expected $ExpectedSha256"
    }

    $sizeMb = [math]::Round((Get-Item $outApk).Length / 1MB, 2)
    Write-Output "VERIFIED_APK=$outApk"
    Write-Output "VERIFIED_SIZE_MB=$sizeMb"
} finally {
    Pop-Location
}
