param([switch]$CpuOnly,[switch]$Worlds,[switch]$Benchmark)
. "$PSScriptRoot\Env.ps1"
& "$root\Build.ps1" -CpuOnly:$CpuOnly
. "$PSScriptRoot\Env.ps1"
$test=Join-Path $build "tests\$([guid]::NewGuid().ToString('N'))"
& "$root\Test-Treasure.ps1" -CpuOnly:$CpuOnly
& "$root\Test-Spawn.ps1" -CpuOnly:$CpuOnly
New-Item -ItemType Directory $test -Force |Out-Null
Push-Location $test
try{
    $cases=@((Get-Content "$root\fixtures\seeds.txt");'0';'-1';'1';'9223372036854775807';'-9223372036854775808';'281474976710656';'281474976710657';'-281474976710655';(-250..250))
    $cases | Set-Content case.txt -Encoding ascii
    $engines=if($CpuOnly){@('cpu')}else{@('cpu','gpu')}
    foreach($engine in $engines){
        & "$build\$engine.exe" trace case.txt 320 | Out-File "$engine.txt" -Encoding ascii
        if($LASTEXITCODE){throw "trace failed $engine"}
        & "$build\$engine.exe" cap -600000000 50000 72 | Out-File "$engine.cap" -Encoding ascii
        if($LASTEXITCODE){throw "cap failed $engine"}
        if($Benchmark){
            & "$build\$engine.exe" bench -600000000 262144 | Out-File "$engine.csv" -Encoding ascii
            if($LASTEXITCODE){throw "benchmark failed $engine"}
        }
    }
    if(!$CpuOnly){
        foreach($suffix in 'txt','cap'){
            if((Get-FileHash "cpu.$suffix").Hash -ne (Get-FileHash "gpu.$suffix").Hash){throw "CPU / CUDA $suffix mismatch"}
        }
    }
    $vm=@('-Xmx5G','-XX:ActiveProcessorCount=8')
    Invoke-Checked java ($vm+@('Oracle','case.txt','cpu.txt','320'))
    Invoke-Checked javac @('-encoding','UTF-8','-d','.',"$root\tests\TerrainOracle.java")
    $gpu=if($CpuOnly){'-'}else{"$build\gpu.exe"}
    $terrain=@('-cp',"$env:CLASSPATH;.",'TerrainOracle',"$root\fixtures\seeds.txt","$build\cpu.exe",$gpu)
    if($Worlds){$terrain+='worlds'}
    Invoke-Checked java ($vm+$terrain)
    $argsGate=@("-DnativeExe=$build\cpu.exe","-DgpuExe=$build\gpu.exe",'-DnetherGate=true')
    if(!$CpuOnly){$argsGate+='-Dcompare=true'}
    $argsGate+=@('Gate',"$root\fixtures\seeds.txt",'kept.txt')
    if($Benchmark){$argsGate+='50000'}
    Invoke-Checked java ($vm+$argsGate)
    $kept=Get-Content kept.txt
    foreach($seed in Get-Content "$root\fixtures\Latest-21.txt"){if($seed -notin $kept){throw "missed $seed"}}
    if($Worlds){
        Invoke-Checked java ($vm+@('Survey',"$root\fixtures\seeds.txt",'generated.jsonl'))
        Invoke-Checked java ($vm+@('Report','generated.jsonl','reports','0'))
        Invoke-Checked javac @('-encoding','UTF-8','-d','.',"$root\tests\LimitRegression.java")
        Invoke-Checked java ($vm+@('-cp',"$env:CLASSPATH;.",'LimitRegression'))
        & "$root\Regression.ps1" -SurveyFile "$test\generated.jsonl" -OutputFolder "$test\reports"
        foreach($seed in Get-Content reports/seeds.txt){if($seed -notin $kept){throw "gate missed $seed"}}
    }
    Write-Host "PASS. Evidence in $test"
}finally{Pop-Location}
