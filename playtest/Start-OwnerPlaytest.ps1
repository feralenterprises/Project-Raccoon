param([switch]$CheckOnly)
$ErrorActionPreference = 'Stop'

# The same pinned JDK as the existing owner playtest (Start-OwnerPlaytest.ps1 on main): shared, never global.
$JdkName = 'jdk-11.0.33+10'
$JdkImplementor = 'Temurin-11.0.33+10'
$JdkZipUrl = 'https://github.com/adoptium/temurin11-binaries/releases/download/jdk-11.0.33%2B10/OpenJDK11U-jdk_x64_windows_hotspot_11.0.33_10.zip'
$JdkZipHash = 'cff2e75657c96a718974732b4a7b2c81a245a0b2ea44e6d8ea08cd0248d8fa9d'
$BootstrapUrl = 'https://static.runelite.net/bootstrap.json'
$TestedClient = '1.13.10'
$Here = Split-Path -Parent $PSScriptRoot
$Lib = $PSScriptRoot
$Root = Join-Path $env:USERPROFILE 'RaccoonPlaytest'
$GateRoot = Join-Path $Root 'q1-waystation'
function Say([string]$m) { Write-Host $m }

function Assert-NotElevated {
    $id = [Security.Principal.WindowsIdentity]::GetCurrent()
    $p = New-Object Security.Principal.WindowsPrincipal($id)
    if ($p.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        throw 'This window runs as administrator. Close it and start PLAY-RACCOON.cmd normally (double-click, not "Run as administrator").'
    }
}

function Assert-Plain([string]$Path) {
    # Every existing component of the path must be a plain folder, never a link or junction.
    $p = [IO.Path]::GetFullPath($Path)
    while ($p -and (Split-Path -Parent $p)) {
        if (Test-Path -LiteralPath $p) {
            $item = Get-Item -LiteralPath $p -Force
            if ($item.Attributes -band [IO.FileAttributes]::ReparsePoint) { throw "Refusing: $p is a link or junction." }
        }
        $p = Split-Path -Parent $p
    }
}

function Test-PinnedJdk([string]$JdkHome) {
    if (!$JdkHome -or !(Test-Path -LiteralPath (Join-Path $JdkHome 'release'))) { return $false }
    foreach ($exe in @('bin\java.exe', 'release')) { if (!(Test-Path -LiteralPath (Join-Path $JdkHome $exe) -PathType Leaf)) { return $false } }
    $release = Get-Content -LiteralPath (Join-Path $JdkHome 'release')
    return ($release -ccontains 'IMPLEMENTOR="Eclipse Adoptium"') -and ($release -ccontains "IMPLEMENTOR_VERSION=`"$JdkImplementor`"") -and
        ($release -ccontains 'OS_NAME="Windows"') -and ($release -ccontains 'OS_ARCH="x86_64"')
}

function Get-File([string]$Url, [string]$Dest, [string]$Hash) {
    [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    $tmp = "$Dest.download"
    $client = New-Object Net.WebClient
    try { $client.DownloadFile($Url, $tmp) } catch { throw "Download failed: $Url ($($_.Exception.Message)). Check the internet connection and retry." } finally { $client.Dispose() }
    if ((Get-FileHash -Algorithm SHA256 -LiteralPath $tmp).Hash -ine $Hash) { Remove-Item -LiteralPath $tmp -Force; throw "Downloaded file does not match its SHA-256: $Url. Nothing was installed." }
    Move-Item -LiteralPath $tmp -Destination $Dest -Force
}

function Use-PinnedJdk {
    $jdkRoot = Join-Path $Root 'jdk'
    $managed = Join-Path $jdkRoot $JdkName
    if (!(Test-PinnedJdk $managed)) {
        New-Item -ItemType Directory -Force -Path $jdkRoot | Out-Null
        Assert-Plain $jdkRoot
        $zip = Join-Path $jdkRoot ('.download-' + [guid]::NewGuid().ToString('N') + '.zip')
        $extract = "$zip.extract"
        Say 'Downloading Temurin 11.0.33+10 for the playtest only (about 190 MB, first time only). Your other Java installs are not changed.'
        Get-File $JdkZipUrl $zip $JdkZipHash
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::ExtractToDirectory($zip, $extract)
        if (!(Test-PinnedJdk (Join-Path $extract $JdkName))) { throw 'The downloaded Java runtime is not Temurin 11.0.33+10 for Windows x64.' }
        [IO.Directory]::Move((Join-Path $extract $JdkName), $managed)
        Remove-Item -LiteralPath $zip -Force
        Remove-Item -LiteralPath $extract -Recurse -Force
    }
    Say "PASS  pinned JDK $JdkImplementor"
    $managed
}

function Use-RuneLite {
    # The official RuneLite bootstrap lists the current client and every library with its SHA-256 and size; each file
    # is downloaded once from the URL it names and verified. When the client is the tested 1.13.10, every library is
    # also checked against the Gate C lock made from the build's own classpath.
    [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    try { $boot = (Invoke-WebRequest -UseBasicParsing -TimeoutSec 20 -Uri $BootstrapUrl).Content | ConvertFrom-Json }
    catch { throw "Could not read the RuneLite bootstrap ($BootstrapUrl). Check the internet connection and retry." }
    $version = [string]$boot.version
    if ($version -notmatch '^[0-9]+(\.[0-9]+)+$') { throw 'Invalid RuneLite version' }
    if ($version -ne $TestedClient) { throw "RuneLite is now $version. Pull an updated playtest for this client (developer dependencies are pinned to $TestedClient)." }
    else { Say "PASS  RuneLite $version (the tested client)" }
    $lock = @{}
    foreach ($l in Get-Content -LiteralPath (Join-Path $Lib 'runelite-1.13.10.lock')) { $p = $l -split ' '; if ($p.Count -eq 2) { $lock[$p[0]] = $p[1] } }
    $dir = Join-Path $GateRoot "runelite\$version"
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    Assert-Plain $dir
    $jars = @()
    foreach ($a in $boot.artifacts) {
        if ($a.path -notmatch '^https://' -or $a.hash -notmatch '^[0-9a-f]{64}$') { throw 'Invalid RuneLite artifact' }
        if ($a.platform) {
            $win = $false
            foreach ($pl in $a.platform) { if ($pl.name -eq 'win' -and (!$pl.arch -or $pl.arch -in @('x86_64', 'amd64'))) { $win = $true } }
            if (!$win) { continue }
        }
        if ($a.name -notmatch '^[A-Za-z0-9._+-]+\.jar$') { throw "Unexpected artifact name in the bootstrap: $($a.name)" }
        if ($version -eq $TestedClient -and $lock.ContainsKey($a.name) -and $lock[$a.name] -ine $a.hash) { throw "Bootstrap hash for $($a.name) differs from the Gate C lock." }
        # The slim runtime API omits gameval constants used by the plugin.
        if ($a.name -eq "runelite-api-$version-runtime.jar") { continue }
        $dest = Join-Path $dir $a.name
        if (!(Test-Path -LiteralPath $dest) -or (Get-FileHash -Algorithm SHA256 -LiteralPath $dest).Hash -ine $a.hash) {
            Say "Downloading $($a.name)"
            Get-File $a.path $dest $a.hash
        }
        $jars += $dest
    }
    # Restore the official developer API and developer-mode libraries omitted from bootstrap.
    $rlRepo = 'https://repo.runelite.net/net/runelite'
    $central = 'https://repo.maven.apache.org/maven2'
    foreach ($url in @(
        "$rlRepo/runelite-api/$version/runelite-api-$version.jar",
        "$rlRepo/jagexauth/0.3/jagexauth-0.3.jar",
        "$rlRepo/jshell/$version/jshell-$version.jar",
        "$rlRepo/flatlaf-extras/3.2.5-rl4/flatlaf-extras-3.2.5-rl4.jar",
        "$central/com/github/weisj/jsvg/1.2.0/jsvg-1.2.0.jar",
        "$central/com/fifesoft/autocomplete/3.1.1/autocomplete-3.1.1.jar",
        "$central/com/fifesoft/rsyntaxtextarea/3.1.2/rsyntaxtextarea-3.1.2.jar",
        "$central/org/jetbrains/annotations/23.0.0/annotations-23.0.0.jar"
    )) {
        $file = $url.Split('/')[-1]
        $dest = Join-Path $dir $file
        if (!$lock.ContainsKey($file)) { throw "Missing developer dependency pin: $file" }
        if (!(Test-Path -LiteralPath $dest) -or (Get-FileHash -Algorithm SHA256 -LiteralPath $dest).Hash -ine $lock[$file]) {
            Get-File $url $dest $lock[$file]
        }
        if ($jars -notcontains $dest) { $jars += $dest }
    }
    foreach ($file in $lock.Keys) {
        if ($jars -notcontains (Join-Path $dir $file)) { throw "Incomplete developer classpath: $file" }
    }
    Say "PASS  $($jars.Count) RuneLite files verified by SHA-256 in $dir"
    $jars
}

function Confirm-ClientClosed {
    $session = (Get-Process -Id $PID).SessionId
    $clients = Get-CimInstance Win32_Process -Filter "SessionId = $session AND (Name = 'RuneLite.exe' OR Name = 'java.exe' OR Name = 'javaw.exe')" |
        Where-Object { $_.Name -eq 'RuneLite.exe' -or $_.CommandLine -match 'runelite|raccoon|burrow' }
    if ($clients) { throw 'Close other RuneLite and developer client windows first. Jagex Launcher can stay open.' }
}

if (!$CheckOnly) { Assert-NotElevated; Confirm-ClientClosed }
if (![Environment]::Is64BitOperatingSystem) { throw 'Windows x64 required.' }
foreach ($name in @('JAVA_TOOL_OPTIONS','_JAVA_OPTIONS','JDK_JAVA_OPTIONS','JAVA_OPTIONS','CLASSPATH')) {
    Remove-Item -LiteralPath "Env:$name" -ErrorAction SilentlyContinue
}
Assert-Plain $GateRoot
[IO.Directory]::CreateDirectory($GateRoot) | Out-Null
$guard = [IO.File]::Open((Join-Path $GateRoot 'play.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
$work = Join-Path $GateRoot ([guid]::NewGuid().ToString('N'))
try {
    $jdk = Use-PinnedJdk
    $rl = @(Use-RuneLite)
    if (!$rl.Count) { throw 'No RuneLite dependencies found.' }
    $classes = Join-Path $work 'classes'
    [IO.Directory]::CreateDirectory($classes) | Out-Null
    Push-Location -LiteralPath $Here
    try {
        Say 'Compiling this checkout of Trash Panda Tracker (Q1 + Gate C)...'
        $sources = @(Get-ChildItem -LiteralPath 'src/main/java' -Filter '*.java' -Recurse -File |
            ForEach-Object { '"' + $_.FullName.Substring($Here.Length + 1).Replace('\','/') + '"' })
        $sources += 'playtest/PlayRaccoon.java'
        $list = Join-Path $work 'sources.txt'
        Set-Content -LiteralPath $list -Value $sources -Encoding ASCII
        & (Join-Path $jdk 'bin\javac.exe') --release 11 -encoding UTF-8 -proc:none -cp ($rl -join ';') -d $classes "@$list"
        if ($LASTEXITCODE -ne 0) { throw 'Build failed. No old build will be launched.' }
        $cp = (@($classes, (Join-Path $Here 'src\main\resources')) + $rl) -join ';'
        $java = Join-Path $jdk 'bin\java.exe'
        $entry = 'com.feralenterprises.raccoon.production.PlayRaccoon'
        # STABILITY-002: restore the previously qualified Windows Java2D compatibility path.
        # Both preflight and live startup must use the same options; this does not change the game renderer.
        $compat = @('-Dsun.java2d.d3d=false', '-Dsun.java2d.opengl=false')
        & $java @compat -ea '-Djava.awt.headless=true' -cp $cp $entry --check
        if ($LASTEXITCODE -ne 0) { throw 'Integrated plugin preflight failed.' }
        if (!$CheckOnly) {
            Confirm-ClientClosed
            Say 'Use RuneLite Jagex Accounts if prompted. Close RuneLite to end the playtest.'
            & $java @compat -ea -Xmx1024m -Xss2m -XX:CompileThreshold=1500 -cp $cp $entry
            if ($LASTEXITCODE -ne 0) { throw "RuneLite exited with code $LASTEXITCODE." }
        }
    } finally { Pop-Location }
} finally {
    $guard.Dispose()
    if (Test-Path -LiteralPath $work) { Remove-Item -LiteralPath $work -Recurse -Force }
}
