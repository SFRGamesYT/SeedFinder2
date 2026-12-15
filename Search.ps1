[CmdletBinding()]
param(
  [ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$Profile='recheck',
  [ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$RunName,
  [string]$List,[string]$Start,[string]$Stop,
  [int]$TradeCap=-1,[int]$Gear=-1,[int]$Limit=-1,[int]$Threads=-1,[int]$Batch=-1,[int]$VerifyParallel=-1,
  [switch]$Strict,[switch]$Gpu,[switch]$SkipNetherGate
)
. "$PSScriptRoot\Env.ps1"
if(!$RunName){$RunName=$Profile}
$settings=@{}
foreach($name in 'defaults',$Profile){
    foreach($line in Get-Content -LiteralPath "$root\profiles\$name.properties"){
        if($line -match '^(\w+)=(.+)$'){$settings[$Matches[1]]=$Matches[2].Trim()}
    }
}
if($List){$settings.list=(Resolve-Path -LiteralPath $List).Path}
if($Start -or $Stop){
   if($settings.list){throw 'Choose a range profile for -Start and -Stop'}
   if($Start){$settings.start=$Start}
   if($Stop){$settings.stop=$Stop}
}
if($TradeCap -ge 0){$settings.cap=$TradeCap}
if($Gear -ge 0){$settings.gear=$Gear}
if($Limit -ge 0){$settings.limit=$Limit}
if($Threads -gt 0){$settings.threads=$Threads}
if($Batch -gt 0){$settings.batch=$Batch}
if($VerifyParallel -ge 0){$settings.verifyParallel=$VerifyParallel}
if($Strict){$settings.playerMax=32}
if($Gpu){$settings.nativeExe='gpu.exe'}
if($SkipNetherGate){$settings.netherGate='false'}
if($settings.nativeExe -notin 'cpu.exe','gpu.exe'){throw 'Choose cpu.exe or gpu.exe'}
foreach($k in 'btMax','playerMax','woodMax','entryMax','lavaMax'){
    if([int]$settings[$k] -lt 1 -or [int]$settings[$k] -gt 256){throw "$k must be 1 to 256"}
}
if([int]$settings.heap -lt 2 -or [int]$settings.heap -gt 20){throw 'Choose 2 to 20 GiB heap'}
if([int]$settings.verifyParallel -lt 1 -or [int]$settings.verifyParallel -gt 8){throw 'verifyParallel must be 1 to 8'}
$source=Get-ChildItem "$root\java","$root\native" -File | Sort-Object FullName
$manifest=($source | Get-FileHash).Hash -join ','
$buildId=Join-Path $build 'sources.txt'
if($settings.nativeExe -eq 'gpu.exe'){$buildId=Join-Path $build 'cuda-sources.txt'}
if(!(Test-Path $buildId) -or (Get-Content $buildId -Raw).Trim() -ne $manifest -or !(Test-Path "$build\classes\Run.class") -or !(Test-Path "$build\$($settings.nativeExe)")){
    & "$root\Build.ps1" -CpuOnly:($settings.nativeExe -eq 'cpu.exe')
    . "$root\Env.ps1"
}
$params=@("-Xmx$($settings.heap)G","-XX:ActiveProcessorCount=$($settings.threads)")
foreach($name in 'btMax','playerMax','entryMax','woodMax','lavaMax','gear','cap','threads','batch','limit','nativeExe','netherGate','verifyParallel'){
    $params+="-D$name=$($settings[$name])"
}
$env:SF_THREADS="$($settings.threads)"
$cfg="26.3-v1|$manifest|"+(($params|Where-Object {$_ -notlike '-Dlimit=*'}) -join '|')
if($settings.list){
    $inputFile=$settings.list
    if(![IO.Path]::IsPathRooted($inputFile)){$inputFile=Join-Path $root $inputFile}
    $range=@($inputFile)
    $cfg+='|list|'+(Get-FileHash -LiteralPath $inputFile).Hash
}else{
    $range=@([string]$settings.start,[string]$settings.stop)
    $cfg+='|range|'+($range -join '|')
}
$sha=[Security.Cryptography.SHA256]::Create()
try{$bytes=$sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($cfg))}finally{$sha.Dispose()}
$hash=-join ($bytes|ForEach-Object{$_.ToString('X2')})
$folder=Join-Path $root "runs\$RunName"
New-Item -ItemType Directory -Force $folder|Out-Null
if(!(Test-Path -LiteralPath "$folder\config.txt")){
    $desc=@('Minecraft Java 26.3',"fingerprint=$hash","profile=$Profile")
    $desc+=($settings.Keys|Sort-Object|Where-Object {$_ -notin 'list','limit'}|ForEach-Object {"$_=$($settings[$_])"})
    if($settings.list){$desc+='listSHA256='+(Get-FileHash -LiteralPath $inputFile).Hash}
    $desc | Set-Content -LiteralPath "$folder\config.txt"
}
$job=Join-Path $build "jobs\$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force $job|Out-Null
Push-Location $job
try{
    $params+="-DnativeExe=$build\$($settings.nativeExe)"
    Write-Host "Run $RunName in $folder"
    Invoke-Checked java ($params+@('Run',$folder,$hash)+$range)
}finally{Pop-Location}
