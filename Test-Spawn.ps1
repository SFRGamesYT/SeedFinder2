param([switch]$CpuOnly)
$ErrorActionPreference='Stop'
# Synthetic terrain isolates selection from noise generation. 0 = air,
# b = solid with full top, 5 = water, f = waterlogged full face.
$solid=('0'*131)+'b'
$empty='0 '*256
$cases=@(
    "-548859918 -2 2 64 1 $solid $('0 '*255)"
    "1 0 0 64 1 b5 bf b3 $('0 '*253)"
    "2 0 0 64 2 $empty $('0 '*255)b"
    "3 0 0 64 1 $empty"
    "4 -1 -2 79 121 $($empty*121)"
    "5 0 0 64 121 $($empty*120)b $('0 '*255)"
)
$expected=@(
    '-548859918 -32 68 32 0 -23 25 -7078005691859166850 12 4 0'
    '1 0 -63 2 0'
    '2 31 -63 15 1'
    '3 need-terrain'
    '4 -8 79 -24 121'
    '5 80 -63 -80 120'
)
$engines=if($CpuOnly){@('cpu')}else{@('cpu','gpu')}
foreach($engine in $engines){
    $rows=@($cases | & "$PSScriptRoot\build\$engine.exe" spawn 32)
    if($LASTEXITCODE -or $rows.Count -ne $cases.Count){throw "$engine spawn command failed"}
    for($i=0;$i -lt $expected.Count;$i++){
        if(($rows[$i]+' ').StartsWith($expected[$i]+' ')){continue}
        throw "$engine expected $($expected[$i]), got $($rows[$i])"
    }
    Write-Host "PASS $engine $($rows.Count) spawn selection cases"
}
