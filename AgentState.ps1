param([Parameter(Mandatory, Position=0)][ValidateSet('handoff','resume')][string]$Action)
$ErrorActionPreference='Stop'

# Prefer Git for Windows when toolchains put a different MSYS Git first.
$git=Join-Path $env:ProgramFiles 'Git\cmd\git.exe'
if(!(Test-Path -LiteralPath $git)){$git=(Get-Command git.exe -CommandType Application).Source}
function Read-ProjectGit {
    $lines=& $git --no-optional-locks -C $PSScriptRoot -c core.quotepath=false @args
    if($LASTEXITCODE){throw "Git exited with code $LASTEXITCODE"}
    $lines
}

$head=Read-ProjectGit rev-parse --verify HEAD
$status=@(Read-ProjectGit status --short --branch --untracked-files=all)
$index=@(Read-ProjectGit diff --cached --raw --no-abbrev --no-ext-diff)
# A second edit can leave the same ' M' marker. Include file contents in a
# local digest without saving patches, file contents or environment variables.
$hashes=foreach($name in (Read-ProjectGit ls-files --modified --others --exclude-standard)){
    $path=Join-Path $PSScriptRoot $name
    if(Test-Path -LiteralPath $path -PathType Leaf){
        $file=Get-Item -Force -LiteralPath $path
        if(!($file.Attributes -band [IO.FileAttributes]::ReparsePoint) -and $file.Length -le 16MB){
            $name+' '+(Get-FileHash -Algorithm SHA256 -LiteralPath $path).Hash
        }else{"$name skip-content $($file.Length)"}
    }
}
$utf8=[Text.UTF8Encoding]::new($false)
$sha=[Security.Cryptography.SHA256]::Create()
try{
    $bytes=$utf8.GetBytes((@($head)+$status+$index+@($hashes)) -join "`n")
    $digest=[BitConverter]::ToString($sha.ComputeHash($bytes)).Replace('-','')
}finally{$sha.Dispose()}

$folder=Join-Path $PSScriptRoot 'build\agent-switch'
$snapshot=Join-Path $folder 'latest.json'
if($Action -eq 'handoff'){
    $record=[ordered]@{
        utc=[DateTime]::UtcNow.ToString('o')
        head=$head
        status=$status
        digest=$digest
    }
    New-Item -ItemType Directory -Path $folder -Force | Out-Null
    $temp=Join-Path $folder ([guid]::NewGuid().ToString('N')+'.tmp')
    [IO.File]::WriteAllText($temp,($record|ConvertTo-Json),$utf8)
    if([IO.File]::Exists($snapshot)){
        [IO.File]::Replace($temp,$snapshot,(Join-Path $folder 'previous.json'))
    }else{[IO.File]::Move($temp,$snapshot)}
    'Saved Git snapshot in build/agent-switch/latest.json'
}else{
    $saved=$null
    if(Test-Path -LiteralPath $snapshot){
        try{
            $record=Get-Content -Raw -Encoding UTF8 -LiteralPath $snapshot | ConvertFrom-Json
            if($record.head -match '^[a-f0-9]{40,64}$' -and $record.digest -match '^[a-f0-9]{64}$'){$saved=$record}
        }catch{Write-Warning 'Unreadable snapshot. Using live Git state.'}
    }
    if(!$saved){
        'No usable snapshot. Recover from HANDOFF.md, docs/PROGRESS.md and live Git.'
    }else{
        "Last handoff $($saved.utc) at $($saved.head)"
        if($saved.digest -ne $digest){
            'Checkout changed since handoff. Review the previous status and current diffs.'
            $saved.status
        }else{'Snapshot matches. Inspect the outstanding work before continuing.'}
    }
}
"Current HEAD $head"
$status
Read-ProjectGit log -5 --oneline
