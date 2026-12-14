param([Parameter(Mandatory)][string]$SurveyFile,[Parameter(Mandatory)][string]$OutputFolder)
$ErrorActionPreference='Stop'
$worlds=Get-Content -LiteralPath $SurveyFile | ConvertFrom-Json -Depth 64
$truth=@{}
foreach($w in $worlds){if($truth.ContainsKey($w.seed)){throw 'Duplicate generated seed'};$truth[$w.seed]=$w}
if($truth.Count -ne 55){throw "Expected 55 worlds, got $($truth.Count)"}
$folder=New-Item -ItemType Directory -Path $OutputFolder -Force
$rows=foreach($old in @((Import-Csv "$PSScriptRoot\fixtures\Latest-21.csv")+(Import-Csv "$PSScriptRoot\fixtures\Earlier-6.csv"))){
    $v=$truth[$old.seed]
    $chest=$v.treasure | Where-Object pos -eq "$($old.treasureX) $($old.treasureY) $($old.treasureZ)"
    $obs=[int]$old.chestObsidian
    $both=if($obs -ge 20){$v.to16}else{[math]::Max([int]$v.to16,[int]$v.obsidianRolls[19-$obs])}
    [pscustomobject]@{
        seed=$old.seed
        spawnMatch=($v.spawn -eq "$($old.spawnX) $($old.spawnY) $($old.spawnZ)")
        chestMatch=($null -ne $chest -and [int]$old.ironIngots -eq [int]$chest.iron_ingot -and [int]$old.goldIngots -eq [int]$chest.gold_ingot -and [int]$old.tnt -eq [int]$chest.tnt)
        to16Match=([int]$old.ingotsTo16 -eq $v.to16)
        historicalChestObsidian=$obs
        toBothOld=[int]$old.ingotsToBoth
        toBothReplayed=$both
        toBothMatch=([int]$old.ingotsToBoth -eq $both)
        oldBlazePresent=if($old.blazeX){$v.spawners.pos -contains "$($old.blazeX) $($old.blazeY) $($old.blazeZ)"}else{'not recorded'}
        exitCrosscheck=$v.exitComparison
    }
}
$rows | Export-Csv "$folder\historical-comparison.csv"
$bad=@($rows|Where-Object {!$_.spawnMatch -or !$_.chestMatch -or !$_.to16Match -or !$_.toBothMatch})
if($bad.Count){$bad|Format-Table;throw 'Historical loot or spawn mismatch'}
$inputs=foreach($w in $worlds){foreach($c in $w.treasure){"$($w.seed) $($c.pos) $($c.rng) $([int]$c.iron_ingot) $([int]$c.gold_ingot) $([int]$c.tnt)"}}
$inputs | Set-Content "$folder\chests.txt" -Encoding ascii
& "$PSScriptRoot\build\check.exe" "$folder\chests.txt"
if($LASTEXITCODE){throw 'native chest comparison failed'}
Write-Host 'PASS historical 27 spawn, chest loot, pearls and trades using historical chest obsidian'
