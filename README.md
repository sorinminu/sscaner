# SSCANER

Aplicație Android pentru scanarea documentelor în PDF. Detectează automat marginile documentului, corectează perspectiva și salvează paginile într-un singur PDF.

## Stare

Versiunea 0.1.0: scanare cu ML Kit Document Scanner, listă de documente, partajare și ștergere. Fără OCR și fără sincronizare în cloud.

## Cerințe

- Android Studio (versiunea recentă)
- Android 8.0 sau mai nou (minSdk 26)
- Google Play services pe telefon (ML Kit Document Scanner îl folosește)

## Rulare

1. Deschide proiectul în Android Studio.
2. Lasă Gradle să se sincronizeze. Dacă lipsește wrapper-ul Gradle, Android Studio îl generează.
3. Rulează aplicația pe un telefon sau un emulator cu Google Play services.

## Structură

- `app/src/main/java/ro/sorin/sscaner/MainActivity.kt`: interfața Compose și fluxul de scanare.
- `app/src/main/java/ro/sorin/sscaner/DocumentStore.kt`: salvarea, listarea și ștergerea PDF-urilor în memoria aplicației.
- `app/src/main/res/xml/file_paths.xml`: permite partajarea fișierelor prin FileProvider.

## Fonturi

Newsreader și Inter, licențiate sub SIL Open Font License 1.1 (vezi `licenses/`).
