$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$dir = Join-Path $env:TEMP 'pocket-gradle-8.9'
New-Item -ItemType Directory -Force $dir | Out-Null
$zip = Join-Path $dir 'gradle.zip'
if (!(Test-Path (Join-Path $dir 'gradle-8.9\bin\gradle.bat'))) {
 Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-8.9-bin.zip' -OutFile $zip
 Expand-Archive $zip -DestinationPath $dir -Force
}
& (Join-Path $dir 'gradle-8.9\bin\gradle.bat') wrapper --gradle-version 8.9
if ($LASTEXITCODE -ne 0) { throw 'Gradle wrapper generation failed' }
