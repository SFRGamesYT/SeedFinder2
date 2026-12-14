param([switch]$JavaOnly,[switch]$CpuOnly)
. "$PSScriptRoot\Env.ps1"
Push-Location $build
try{
    $bundle=Join-Path $loom 'minecraft-server.jar'
    if((Get-FileHash $bundle -Algorithm SHA1).Hash -ne '33680F5F2AC32864D6D7CF5E56A705FDB3E05F4C'){throw 'Unexpected server bundle'}
    Invoke-Checked jar @('xf',$bundle,'META-INF/libraries')
    . "$PSScriptRoot\Env.ps1"
    Invoke-Checked javac (@('-encoding','UTF-8','-d','classes')+(Get-ChildItem "$root\java\*.java").FullName)
    if(!$JavaOnly){
        & "$root\Native.ps1" -CpuOnly:$CpuOnly
        $source=Get-ChildItem "$root\java","$root\native" -File | Sort-Object FullName
        $id=($source | Get-FileHash).Hash -join ','
        $id | Set-Content "$build\sources.txt"
        if(!$CpuOnly){$id | Set-Content "$build\cuda-sources.txt"}
    }
} finally {Pop-Location}
