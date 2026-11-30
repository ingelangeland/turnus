# Turnus

Android-app som viser når du er på jobb og hjemme i en rotasjon (2/4, 2/3 eller egen).
Hele året vises med jobbdager, reisedager og helligdager markert.

## Installere

Last ned `Turnus.apk` fra siste [utgivelse](https://github.com/ingelangeland/turnus/releases/latest) og åpne den på telefonen.
Etter første installasjon sier appen selv fra når det kommer en ny versjon.

## Lage ny versjon

```powershell
.\release.ps1 "Hva er nytt"
```

Skriptet øker versjonsnummeret, bygger APK-en, laster opp koden og publiserer en ny utgivelse.
Signeringsnøkkelen `android/keystore/turnus.keystore` ligger bare lokalt og må tas vare på.
