param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$Tools = "$Sdk/build-tools/36.0.0",
    [string]$Platform = "$Sdk/platforms/android-36/android.jar"
)
$ErrorActionPreference = 'Stop'
function Invoke-BuildStep {
    param([string]$Tool, [string[]]$Arguments)
    & $Tool @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Tool failed ($LASTEXITCODE)" }
}
$Tools = (Resolve-Path $Tools).Path
$Platform = (Resolve-Path $Platform).Path
$out = Join-Path ([IO.Path]::GetTempPath()) ("thermalvision-" + [guid]::NewGuid())
New-Item -ItemType Directory -Path "$out/classes","$out/res/drawable","$out/dex" | Out-Null
Copy-Item "$PSScriptRoot/heat.xml" "$out/res/drawable/"
Invoke-BuildStep javac @('-encoding','UTF-8','-source','8','-target','8','-cp',$Platform,'-d',"$out/classes","$PSScriptRoot/Warmte.java")
$classes = (Get-ChildItem "$out/classes" -Recurse -Filter *.class).FullName
Invoke-BuildStep java (@('-cp',"$Tools/lib/d8.jar",'com.android.tools.r8.D8','--min-api','29','--lib',$Platform,'--output',"$out/dex") + $classes)
Invoke-BuildStep "$Tools/aapt2.exe" @('compile','--dir',"$out/res",'-o',"$out/res.zip")
Invoke-BuildStep "$Tools/aapt2.exe" @('link',"$out/res.zip",'-I',$Platform,'--manifest',"$PSScriptRoot/AndroidManifest.xml",'-o',"$out/base.apk")
Add-Type -AssemblyName System.IO.Compression.FileSystem
$apk = [IO.Compression.ZipFile]::Open("$out/base.apk",'Update')
try {
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($apk,"$out/dex/classes.dex",'classes.dex') | Out-Null
} finally { $apk.Dispose() }
Invoke-BuildStep "$Tools/zipalign.exe" @('4',"$out/base.apk","$out/ThermalVision-unsigned.apk")
Invoke-BuildStep "$Tools/zipalign.exe" @('-c','4',"$out/ThermalVision-unsigned.apk")
Write-Output "$out/ThermalVision-unsigned.apk"
