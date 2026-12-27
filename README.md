# SSCANER

Aplicație Android pentru scanarea documentelor în PDF. Detectează automat marginile documentului, corectează perspectiva și salvează paginile într-un singur PDF.

## Stare

Versiunea 1.0.0: scanare cu ML Kit Document Scanner, foldere, OCR și căutare după conținut, editarea paginilor
(rotire, ordine, filtre, redactare, semnătură, ștampilă), export Word, partajare (inclusiv cu parolă și în rețeaua
locală), termene de expirare cu memento la 30, 7 și 1 zi și ecranul „Documente cu termen apropiat”, blocare cu amprentă și backup criptat. Fără sincronizare în cloud.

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
- `app/src/main/java/ro/sorin/sscaner/Screens.kt`: ecranele aplicației.
- `app/src/main/java/ro/sorin/sscaner/DocumentStore.kt`: documentele, folderele, indexurile (OCR, metadate) și backup-ul.
- `app/src/main/java/ro/sorin/sscaner/PdfOps.kt`: operațiile pe PDF (randare, editare, filtre, OCR).
- `app/src/main/res/xml/file_paths.xml`: permite partajarea fișierelor prin FileProvider.

## Backup

Backup-ul e un ZIP criptat cu AES-256-GCM, cu cheia derivată din parolă (PBKDF2, 200.000 de iterații).
Formatul curent (`SSC2`) criptează pe bucăți de 1 MiB, deci merge și pentru depozite mari.
Backup-urile vechi (`SSCB`) se pot restaura în continuare.

## Fonturi

Newsreader și Inter, licențiate sub SIL Open Font License 1.1 (vezi `licenses/`).

## Confidențialitate

- Documentele se salvează doar în memoria internă a aplicației; nu există cont, server sau sincronizare.
- Aplicația cere permisiunea INTERNET doar pentru partajarea în rețeaua locală (server HTTP pornit la cerere,
  protejat cu un cod de acces, necriptat) și pentru bibliotecile Google ML Kit, care rulează pe telefon.
  ML Kit poate trimite către Google date tehnice de diagnostic și de utilizare a API-urilor, nu documentele.
- Recunoașterea textului (OCR) și scanarea rulează pe telefon.

## Licență

Codul sursă este publicat sub [licența Apache 2.0](LICENSE). Numele și iconița SSCANER nu sunt incluse în licență
(secțiunea 6): o copie modificată trebuie publicată sub alt nume.
Fonturile Inter și Newsreader au licența SIL Open Font License (vezi `licenses/`).

