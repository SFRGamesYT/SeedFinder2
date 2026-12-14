param([ValidateSet('pause','count','menu')][string]$Action='menu')
$ErrorActionPreference='Stop'
$root=$PSScriptRoot
if($Action -eq 'menu'){
    Write-Host '1    Recheck the 55 saved seeds (default)'
    Write-Host '2    Resume continuation from -524150000 (long search)'
    Write-Host '3    Resume full rescan from -600000000 (long search)'
    Write-Host '4    Smoke test 256 seeds'
    $choice=Read-Host 'Choose a profile or Q to quit'
    $profile=switch($choice){'1'{'recheck'} ''{'recheck'} '2'{'continuation'} '3'{'full'} '4'{'smoke'} default {return}}
    & "$root\Search.ps1" -Profile $profile
    return
}
if($Action -eq 'pause'){
    New-Item -ItemType Directory -Force "$root\runs" | Out-Null
    Set-Content -LiteralPath "$root\runs\pause.request" -Value 'pause'
    Write-Host 'Pause requested. Current verification will finish before checkpointing.'
    return
}
if(!(Test-Path "$root\runs\active.txt")){Write-Host 'No runs yet. 0 candidates.';return}
$active=(Get-Content "$root\runs\active.txt" -Raw).Trim()
if($active -notmatch '^[a-zA-Z0-9_-]+$'){throw 'Bad run name'}
$out="$root\runs\$active"
$count=if(Test-Path "$out\seeds.txt"){[IO.File]::ReadAllLines("$out\seeds.txt").Count}else{0}
Write-Host "$active has $count ranked candidates"
if(Test-Path "$out\status.txt"){Get-Content "$out\status.txt"}
