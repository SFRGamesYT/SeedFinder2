param([Parameter(Mandatory)][string]$Server,[Parameter(Mandatory)][string]$OutputFile)
# Native.ps1 checks the server digest in Env.ps1. Generate local tables from
# the installed version so the repo contains no copied spline data.
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$nodes=[Collections.Generic.List[string]]::new()
$knots=[Collections.Generic.List[string]]::new()
$roots=[Collections.Generic.List[string]]::new()
$axes=@('continents','erosion','ridges','ridges_folded')
$maxDepth=0
function Format-TerrainFloat([float]$Number){
    $s=$Number.ToString('G9',[Globalization.CultureInfo]::InvariantCulture)
    if($s -notmatch '[.E]'){$s+='.0'}
    return $s+'f'
}
function Add-TerrainSpline($Spline,[int]$Depth){
    $script:maxDepth=[Math]::Max($Depth,$script:maxDepth)
    $axis=$axes.IndexOf(($Spline.coordinate -replace '^minecraft:overworld/',''))
    if($axis -lt 0 -or !$Spline.points.Count){throw "Unknown terrain spline $($Spline.coordinate)"}
    $first=$knots.Count
    foreach($point in $Spline.points){$knots.Add('')}
    $i=$first
    foreach($point in $Spline.points){
        $child=-1
        $value='0.0f'
        if($point.value -is [PSCustomObject]){$child=Add-TerrainSpline $point.value ($Depth+1)}
        else{$value=Format-TerrainFloat $point.value}
        $knots[$i]="    {$(Format-TerrainFloat $point.location),$(Format-TerrainFloat $point.derivative),$value,$child},"
        $i++
    }
    $nodes.Add("    {$axis,$first,$($Spline.points.Count)},")
    return ($nodes.Count-1)
}
$jar=[IO.Compression.ZipFile]::OpenRead($Server)
try{
    foreach($key in 'offset','factor','jaggedness'){
        $entry=$jar.GetEntry("data/minecraft/worldgen/density_function/overworld/$key.json")
        $reader=[IO.StreamReader]::new($entry.Open())
        try{$fn=($reader.ReadToEnd() | ConvertFrom-Json).input.second}finally{$reader.Dispose()}
        if($key -eq 'offset'){
            $roots.Add("constexpr float offsetBase=$(Format-TerrainFloat $fn.left);")
            $fn=$fn.right
        }
        $index=Add-TerrainSpline $fn.spline 1
        $roots.Add("constexpr int ${key}Root=$index;")
    }
}finally{$jar.Dispose()}
@(
    "constexpr int splineDepth=$maxDepth;"
    $roots
    '__constant__ Node nodes[]={'
    $nodes
    '};'
    '__constant__ Knot knots[]={'
    $knots
    '};'
) | Set-Content -LiteralPath $OutputFile -Encoding ascii
