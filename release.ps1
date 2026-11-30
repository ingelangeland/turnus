# Bygger en ny versjon av Turnus og publiserer den på GitHub Releases.
# Appen på telefonen finner den automatisk og tilbyr oppdatering.
#
# Bruk:   .\release.ps1 "Hva er nytt i denne versjonen"
# Krever: GitHub CLI (gh) innlogget, og android\keystore\turnus.keystore.

param([Parameter(Mandatory = $true)][string]$Notes)

$ErrorActionPreference = 'Stop'
$root    = $PSScriptRoot
$android = Join-Path $root 'android'
$gradleF = Join-Path $android 'app\build.gradle'
$programs = Join-Path $env:LOCALAPPDATA 'Programs'
$env:JAVA_HOME = (Get-ChildItem $programs -Directory -Filter 'jdk-17*' | Select-Object -First 1).FullName
$gradle  = (Get-ChildItem $programs -Directory -Filter 'gradle-*' | Select-Object -First 1).FullName + '\bin\gradle.bat'
$gh      = Join-Path $env:ProgramFiles 'GitHub CLI\gh.exe'
if (-not $env:JAVA_HOME -or -not (Test-Path $gradle)) { throw 'Fant ikke JDK 17 eller Gradle under ' + $programs }

if (-not (Test-Path (Join-Path $android 'keystore\turnus.keystore'))) { throw 'Mangler signeringsnøkkelen android\keystore\turnus.keystore.' }

# 1. Øk versjonen (versionCode +1, versionName 1.4 -> 1.5)
$text = Get-Content $gradleF -Raw
$code = [int]([regex]::Match($text, 'versionCode (\d+)').Groups[1].Value) + 1
$old  = [regex]::Match($text, "versionName '([\d.]+)'").Groups[1].Value
$parts = $old.Split('.'); $parts[-1] = [string]([int]$parts[-1] + 1); $name = $parts -join '.'
$text = $text -replace 'versionCode \d+', "versionCode $code" -replace "versionName '[\d.]+'", "versionName '$name'"
[IO.File]::WriteAllText($gradleF, $text)
Write-Host "Versjon $old -> $name (kode $code)"

# 2. Bygg
& cmd /c "`"$gradle`" --stop" | Out-Null
if (Test-Path "$android\app\build") { Remove-Item "$android\app\build" -Recurse -Force }
& cmd /c "`"$gradle`" -p `"$android`" assembleRelease --console=plain -q"
if ($LASTEXITCODE -ne 0) { throw 'Bygget feilet.' }
$apk = Join-Path $root 'Turnus.apk'
Copy-Item "$android\app\build\outputs\apk\release\app-release.apk" $apk -Force

# 3. Commit, tag og publiser
git -C $root add -A
git -C $root commit -m "Turnus $name" -m $Notes
git -C $root tag "v$name"
git -C $root push --follow-tags
& $gh release create "v$name" $apk --repo ingelangeland/turnus --title "Turnus $name" --notes $Notes
Write-Host "Publisert Turnus $name."
