# Bygger en ny versjon av Turnus og publiserer den på GitHub Releases.
# Appen på telefonen finner den automatisk og tilbyr oppdatering.
#
# Bruk:   .\release.ps1 "Hva er nytt i denne versjonen"
#         .\release.ps1 "test" -DryRun     (bygger og sjekker, men publiserer ingenting)
# Krever: GitHub CLI (gh) innlogget, og android\keystore\ med turnus.keystore og keystore.properties.

param(
    [Parameter(Mandatory = $true)][string]$Notes,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
$repo    = 'ingelangeland/turnus'
# Fingeravtrykket til signeringssertifikatet. Hver APK må ha akkurat dette, ellers kan ikke appen oppdateres.
$certSha = '3fd0eb3afcabe80bdda488374a2cc0b31472198062e2d4b4ad5fd0c91c6819d4'
# Bare disse stiene blir lastet opp. Alt annet i mappen forblir lokalt.
$publish = @('.gitignore', 'README.md', 'release.ps1',
             'android/build.gradle', 'android/settings.gradle', 'android/gradle.properties',
             'android/app/build.gradle', 'android/app/src')

$root    = $PSScriptRoot
$android = Join-Path $root 'android'
$gradleF = Join-Path $android 'app\build.gradle'
$apk     = Join-Path $root 'Turnus.apk'
$programs = Join-Path $env:LOCALAPPDATA 'Programs'
$env:JAVA_HOME = (Get-ChildItem $programs -Directory -Filter 'jdk-17*' | Select-Object -First 1).FullName
$gradle  = (Get-ChildItem $programs -Directory -Filter 'gradle-*' | Select-Object -First 1).FullName + '\bin\gradle.bat'
$gh      = Join-Path $env:ProgramFiles 'GitHub CLI\gh.exe'
$sdk     = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$apksigner = (Get-ChildItem "$sdk\build-tools" -Directory | Sort-Object Name | Select-Object -Last 1).FullName + '\apksigner.bat'

function Stop-Release($msg) { Write-Host "STOPP: $msg" -ForegroundColor Red; exit 1 }

# ---- 1. Sjekker før noe endres ----
if (-not $env:JAVA_HOME -or -not (Test-Path $gradle)) { Stop-Release "Fant ikke JDK 17 eller Gradle under $programs." }
foreach ($f in 'keystore\turnus.keystore', 'keystore\keystore.properties') {
    if (-not (Test-Path (Join-Path $android $f))) { Stop-Release "Mangler android\$f. Hent den fra sikkerhetskopien." }
}
if (-not $DryRun) {
    if (-not (Test-Path $gh)) { Stop-Release 'GitHub CLI er ikke installert.' }
    & $gh auth status *> $null
    if ($LASTEXITCODE -ne 0) { Stop-Release 'Ikke innlogget på GitHub. Kjør: gh auth login' }
    if ((git -C $root branch --show-current) -ne 'main') { Stop-Release 'Du må stå på grenen main.' }
}

# ---- 2. Øk versjonen (versionCode +1, versionName 1.4 -> 1.5) ----
$original = [IO.File]::ReadAllText($gradleF)   # UTF-8, så æøå i kommentarene beholdes
$code = [int]([regex]::Match($original, 'versionCode (\d+)').Groups[1].Value) + 1
$old  = [regex]::Match($original, "versionName '([\d.]+)'").Groups[1].Value
$parts = $old.Split('.'); $parts[-1] = [string]([int]$parts[-1] + 1); $name = $parts -join '.'
if (-not $DryRun -and (git -C $root tag --list "v$name")) { Stop-Release "Taggen v$name finnes allerede." }
$text = $original -replace 'versionCode \d+', "versionCode $code" -replace "versionName '[\d.]+'", "versionName '$name'"
[IO.File]::WriteAllText($gradleF, $text)
Write-Host "Versjon $old -> $name (kode $code)"

try {
    # ---- 3. Bygg ----
    & cmd /c "`"$gradle`" --stop" | Out-Null
    if (Test-Path "$android\app\build") { Remove-Item "$android\app\build" -Recurse -Force }
    & cmd /c "`"$gradle`" -p `"$android`" assembleRelease --no-daemon --console=plain -q"
    if ($LASTEXITCODE -ne 0) { throw 'Bygget feilet.' }
    Copy-Item "$android\app\build\outputs\apk\release\app-release.apk" $apk -Force

    # ---- 4. Sjekk at APK-en er signert med riktig nøkkel ----
    $certs = & cmd /c "`"$apksigner`" verify --print-certs `"$apk`" 2>&1"
    if ($LASTEXITCODE -ne 0 -or -not ($certs -match "SHA-256 digest: $certSha")) {
        throw 'APK-en er ikke signert med Turnus-nøkkelen. Telefonen ville avvist oppdateringen.'
    }
    Write-Host 'Signaturen er riktig.'
} catch {
    [IO.File]::WriteAllText($gradleF, $original)   # sett versjonen tilbake
    Stop-Release $_.Exception.Message
}

if ($DryRun) {
    [IO.File]::WriteAllText($gradleF, $original)
    Write-Host "Prøvebygg OK ($name). Ingenting er publisert, og versjonen er satt tilbake."
    exit 0
}

# ---- 5. Last opp bare app-filene, og stopp hvis noe hemmelig er med ----
git -C $root add -- $publish
$staged = git -C $root diff --cached --name-only
$bad = $staged | Where-Object { $_ -match '(?i)keystore|\.jks$|\.apk$|\.properties$' -and $_ -ne 'android/gradle.properties' }
if ($bad) {
    git -C $root reset -q
    [IO.File]::WriteAllText($gradleF, $original)
    Stop-Release ("Disse filene skal ikke publiseres: " + ($bad -join ', '))
}
git -C $root commit -q -m "Turnus $name" -m $Notes
git -C $root tag "v$name"
git -C $root push -q origin main "v$name"
if ($LASTEXITCODE -ne 0) { Stop-Release "Opplasting til GitHub feilet. Versjonen er lagret lokalt. Prøv igjen med: git push origin main v$name, og deretter: gh release create v$name Turnus.apk --repo $repo" }
& $gh release create "v$name" $apk --repo $repo --title "Turnus $name" --notes $Notes
if ($LASTEXITCODE -ne 0) { Stop-Release 'Kunne ikke lage utgivelsen på GitHub.' }
Write-Host "Publisert Turnus $name." -ForegroundColor Green
