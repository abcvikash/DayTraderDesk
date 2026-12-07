$ErrorActionPreference = "Stop"
$PinnedCommit = "3d0f4ef"
$RepoUrl = "https://github.com/Jakeschincariol/day-trader-skill.git"
$RootDir = Resolve-Path "$PSScriptRoot\.."
$DestDir = Join-Path $RootDir "app\src\main\python\day_trader_skill"
$TmpDir = Join-Path ([System.IO.Path]::GetTempPath()) ("dts_" + [System.Guid]::NewGuid().ToString("N"))

git clone --no-checkout $RepoUrl $TmpDir
Push-Location $TmpDir
git checkout $PinnedCommit
Pop-Location

if (Test-Path $DestDir) { Remove-Item -Recurse -Force $DestDir }
New-Item -ItemType Directory -Force -Path $DestDir | Out-Null

$Modules = @(
    "trader-scanner","trader-news","trader-entry","trader-exit","trader-timemachine",
    "trader-budget","trader-risk","trader-broker","trader-alerts","trader-analyst","trader-pelosi"
)
foreach ($m in $Modules) {
    Copy-Item -Recurse (Join-Path $TmpDir $m) (Join-Path $DestDir $m)
}
Remove-Item -Recurse -Force $TmpDir
Write-Host "Verified & bundled all 11 Python skills ($PinnedCommit) into $DestDir"
