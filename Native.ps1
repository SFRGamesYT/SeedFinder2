param([switch]$CpuOnly)
$ErrorActionPreference='Stop'
if(!$CpuOnly){
    . "$PSScriptRoot\Env.ps1"
    & "$root\native\TerrainTables.ps1" -Server $mc -OutputFile "$build\terrain-tables.cuh"
}
$vswhere=Join-Path ([Environment]::GetFolderPath('ProgramFilesX86')) 'Microsoft Visual Studio\Installer\vswhere.exe'
$vs= & $vswhere -latest -products '*' -version '[17,18)' -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath
if(!$vs){throw 'Install the VS 2022 C++ x64 build tools'}
$vc=Join-Path $vs 'VC\Auxiliary\Build\vcvars64.bat'
Push-Location "$PSScriptRoot\build"
try{
    $kits=Join-Path ([Environment]::GetFolderPath('ProgramFilesX86')) 'Windows Kits\10'
    $sdk=Get-ChildItem "$kits\Include" -Directory | Where-Object {Test-Path "$($_.FullName)\ucrt\math.h"} | Sort-Object Name | Select-Object -Last 1
    if(!$sdk){throw 'Windows SDK headers missing'}
    $inc=$sdk.FullName
    $lib="$kits\Lib\$($sdk.Name)"
    $compile = @"
@echo off
set "TEMP=%CD%"
set "TMP=%CD%"
call "$vc" >nul || exit /b 1
set "INCLUDE=%INCLUDE%;$inc\ucrt;$inc\shared;$inc\um;$inc\winrt"
set "LIB=%LIB%;$lib\ucrt\x64;$lib\um\x64"
set "PATH=$kits\bin\$($sdk.Name)\x64;%PATH%"
cl /nologo /std:c++17 /EHsc /O2 /Fe:check.exe ..\native\check.cpp || exit /b 1
cl /nologo /std:c++17 /EHsc /O2 /Fe:cpu.exe ..\native\main.cpp || exit /b 1
"@
    if(!$CpuOnly){$compile+="`r`nnvcc --use-local-env -x cu -std=c++17 -O3 --fmad=false -arch=sm_89 -o gpu.exe ..\native\main.cpp || exit /b 1"}
    Set-Content -Path compile.cmd -Value $compile -Encoding ascii
    & $env:ComSpec /d /c compile.cmd
    if($LASTEXITCODE){throw "Native build failed $LASTEXITCODE"}
} finally{Pop-Location}
