$ErrorActionPreference='Stop'
$root=$PSScriptRoot
$build=Join-Path $root 'build'
$loom=Join-Path $HOME '.gradle\caches\fabric-loom\26.3'
if($env:SF_LOOM){ $loom=$env:SF_LOOM }
$mc=Join-Path $loom 'minecraft-extracted_server.jar'
$jdk=$env:SF_JDK
if(!$jdk){ $jdk=(Get-ChildItem "$HOME\.jdks\ms-25*" -Directory | Sort-Object Name | Select-Object -Last 1).FullName }
if(!(Test-Path "$jdk\bin\javac.exe")){throw 'Set SF_JDK to the JDK 25 directory'}
if((Get-FileHash $mc).Hash -ne 'A362163EEC5D1612D520772BC16E5B39C09E3B234FDC045F56BF544284EE8AE6'){throw 'Expected the 26.3 vanilla server from Loom'}
New-Item -ItemType Directory -Force $build | Out-Null
$env:Path="$jdk\bin;$env:Path"
$env:CLASSPATH="$build\classes;$mc;" + ((Get-ChildItem "$build\META-INF\libraries" -Filter *.jar -Recurse -ErrorAction SilentlyContinue).FullName -join ';')
function Invoke-Checked([string]$program, [string[]]$params){
    & $program @params
    if($LASTEXITCODE){throw "$program failed with $LASTEXITCODE"}
}
