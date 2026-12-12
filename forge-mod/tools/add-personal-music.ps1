# Combine a built DFcraft mod and a locally prepared music resource pack.
# This does not upload either file. Requires Windows PowerShell 5.1 or PowerShell 7.
param(
    [Parameter(Mandatory=$true)][string]$ModJar,
    [Parameter(Mandatory=$true)][string]$MusicPack,
    [string]$OutputJar = 'DFcraft-with-music.jar'
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$mod = (Resolve-Path -LiteralPath $ModJar).Path
$pack = (Resolve-Path -LiteralPath $MusicPack).Path
$out = [System.IO.Path]::GetFullPath($OutputJar)
if ($out -eq $mod -or $out -eq $pack) { throw 'Output must be a new file, not the input JAR or pack.' }
if (Test-Path -LiteralPath $out) { throw 'Output already exists; choose another output file.' }
$source = [System.IO.Compression.ZipFile]::OpenRead($pack)
try {
    $sounds = @($source.Entries | Where-Object { $_.FullName -match '^assets/dfcraft/sounds/music/(spotify_([1-9]|1[0-9]|20)|lipstick)\.ogg$' })
    $definitions = $source.GetEntry('assets/dfcraft/sounds.json')
    if (!$definitions -or $sounds.Count -eq 0) { throw 'Music pack is missing sounds.json or OGG tracks.' }
    $names = @{}; foreach ($entry in @($definitions) + $sounds) {
        if ($names.ContainsKey($entry.FullName)) { throw "Duplicate entry: $($entry.FullName)" }
        $names[$entry.FullName] = $true
    }
    Copy-Item -LiteralPath $mod -Destination $out
    try {
        $target = [System.IO.Compression.ZipFile]::Open($out, [System.IO.Compression.ZipArchiveMode]::Update)
        try {
            if (!$target.GetEntry('META-INF/mods.toml')) { throw 'Input is not a Forge mod JAR.' }
            foreach ($entry in @($definitions) + $sounds) {
                $old = $target.GetEntry($entry.FullName); if ($old) { $old.Delete() }
                $added = $target.CreateEntry($entry.FullName, [System.IO.Compression.CompressionLevel]::NoCompression)
                $inputStream = $entry.Open(); $outputStream = $added.Open()
                try { $inputStream.CopyTo($outputStream) } finally { $outputStream.Dispose(); $inputStream.Dispose() }
            }
        } finally { $target.Dispose() }
    } catch { Remove-Item -LiteralPath $out -ErrorAction SilentlyContinue; throw }
} finally { $source.Dispose() }
Write-Host "Created $out with $($sounds.Count) music tracks."
