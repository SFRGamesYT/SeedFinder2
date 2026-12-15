param([switch]$CpuOnly)
$ErrorActionPreference='Stop'
$root=$PSScriptRoot
$rows=@(Import-Csv "$root\fixtures\Latest-21.csv"; Import-Csv "$root\fixtures\Earlier-6.csv")
$inputRows=@($rows | ForEach-Object {
    $x=[int]([Math]::Floor([double]$_.treasureX/16)*16)
    $z=[int]([Math]::Floor([double]$_.treasureZ/16)*16)
    "$($_.seed) $x $z"
})
$engines=if($CpuOnly){@('cpu')}else{@('cpu','gpu')}
$baseline=$null
foreach($engine in $engines){
    $output=@($inputRows | & "$root\build\$engine.exe" chests)
    if($LASTEXITCODE -or $output.Count -ne $rows.Count){throw "$engine chest command failed"}
    for($i=0;$i -lt $rows.Count;$i++){
        $v=$output[$i].Split(' ')
        $r=$rows[$i]
        if($v[0] -ne $r.seed -or [int]$v[2] -ne [int]$r.ironIngots -or [int]$v[3] -ne [int]$r.goldIngots -or [int]$v[4] -ne [int]$r.tnt){
            throw "$engine loot mismatch: $($r.seed): $($output[$i])"
        }
    }
    if($null -ne $baseline -and ($baseline -join "`n") -cne ($output -join "`n")){throw 'CPU/CUDA loot RNG mismatch'}
    $baseline=$output
    Write-Host "PASS $engine $($rows.Count) historical treasure loot checks"
}
