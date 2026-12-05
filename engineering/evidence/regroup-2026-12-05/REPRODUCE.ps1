param(
 [Parameter(Mandatory=$true)][string]$Repository,
 [string]$JavaHome = (Join-Path $env:USERPROFILE 'RaccoonPlaytest/jdk/jdk-11.0.33+10'),
 [string]$OutputDirectory = (Join-Path $env:TEMP ('raccoon-regroup-' + [guid]::NewGuid().ToString('N')))
)
$ErrorActionPreference = 'Stop'
$manifest = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'source-manifest.json') -Raw | ConvertFrom-Json
$sourceRoot = Join-Path $OutputDirectory 'src'
$classes = Join-Path $OutputDirectory 'classes'
[void](New-Item -ItemType Directory -Force -Path $sourceRoot,$classes)
$utf8 = New-Object System.Text.UTF8Encoding($false)
foreach ($entry in $manifest.files) {
 $revisionPath = $entry.ref + ':' + $entry.path
 $source = & git -C $Repository show $revisionPath
 if ($LASTEXITCODE -ne 0) { throw ('Missing pinned source: ' + $revisionPath) }
 $javaOffset = $entry.path.IndexOf('/java/')
 if ($javaOffset -lt 0) { throw 'Invalid source path' }
 $relative = $entry.path.Substring($javaOffset + 6)
 $destination = Join-Path $sourceRoot $relative
 [void](New-Item -ItemType Directory -Force -Path (Split-Path $destination -Parent))
 [IO.File]::WriteAllText($destination, (($source -join [Environment]::NewLine) + [Environment]::NewLine), $utf8)
}
$probeSource = Join-Path $PSScriptRoot 'RegroupReviewProbe.java'
$probeDestination = Join-Path $sourceRoot 'com/feralenterprises/raccoon/playtest/r02/objective/RegroupReviewProbe.java'
Copy-Item -LiteralPath $probeSource -Destination $probeDestination
$reviewSources = Get-ChildItem -LiteralPath $sourceRoot -Recurse -Filter *.java | ForEach-Object FullName
& (Join-Path $JavaHome 'bin/javac.exe') --release 11 -encoding UTF-8 -d $classes $reviewSources
if ($LASTEXITCODE -ne 0) { throw 'Selected-source compile failed' }
foreach ($attempt in 1,2) {
 & (Join-Path $JavaHome 'bin/java.exe') '-Djava.awt.headless=true' -cp $classes com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTests 2>&1 | Tee-Object -FilePath (Join-Path $OutputDirectory ('author-' + $attempt + '.txt'))
 Write-Output ('Author exit: ' + $LASTEXITCODE)
}
& (Join-Path $JavaHome 'bin/java.exe') '-Djava.awt.headless=true' -cp $classes com.feralenterprises.raccoon.playtest.r02.objective.RegroupReviewProbe $OutputDirectory 2>&1 | Tee-Object -FilePath (Join-Path $OutputDirectory 'probe.txt')
Write-Output ('Probe exit: ' + $LASTEXITCODE)
Write-Output ('Review outputs: ' + $OutputDirectory)
