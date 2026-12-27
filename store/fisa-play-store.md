# Fișa pentru Google Play Console — SSCANER

## Date generale
- **Nume aplicație:** SSCANER
- **Pachet:** ro.sorin.sscaner
- **Limbă implicită:** Română
- **Tip:** Aplicație (nu joc)
- **Gratuită:** Da
- **Reclame:** Nu

## Descriere scurtă (max 80 caractere)
Scanează documente în PDF, cu decupare automată. Fără cont și fără reclame.

## Descriere completă
SSCANER transformă telefonul într-un scaner de documente simplu și rapid.

Fotografiază o pagină sau mai multe și aplicația o decupează automat, corectează perspectiva și salvează rezultatul ca PDF. Poți adăuga pagini la un document existent, îl poți împărți sau îmbina și poți aplica filtre de gri sau alb-negru.

Ce poți face:
- scanare cu decupare automată și corectarea perspectivei
- mai multe pagini într-un singur document
- foldere, favorite, etichete și căutare după nume sau după textul recunoscut (OCR)
- denumire automată a documentului după textul din pagină
- semnătură pe pagină, rotire, reordonare și ștergere de pagini
- export în Word (cu textul recunoscut) și trimitere prin orice aplicație
- backup criptat cu parolă și restaurare
- trimitere fără păstrare: copie temporară, ștearsă automat după o oră
- partajare în rețeaua locală, din browser, cu cod de acces
- import PDF din meniu
- blocare cu amprenta sau codul telefonului
- temă luminoasă sau întunecată

Confidențialitate: documentele rămân pe telefonul tău. Aplicația nu cere cont și nu afișează reclame. Partajarea în rețea locală pornește doar la cererea ta și nu iese din rețeaua ta Wi‑Fi.

## Grafică
- Iconă 512×512: store/icon-512.png
- Grafică de prezentare 1024×500: store/feature-graphic-1024x500.png
- Capturi de ecran: minim 2, de pe telefon (făcute de tine: scanare, listă cu foldere, editor de pagini, setări)

## Politica de confidențialitate
Ai nevoie de un link public către store/politica-confidentialitate.md (politica e completată cu nume, dată și email). După ce repo-ul devine public, poți folosi direct linkul spre fișier din GitHub sau GitHub Pages (gratuit pentru repo-uri publice). Dacă politica e deja publicată în altă parte (de exemplu un gist), actualizează și acea copie.

## Formularul „Siguranța datelor”
Documentele nu sunt colectate. Bibliotecile Google ML Kit (scanare și recunoașterea textului) trimit însă către Google
date tehnice de diagnostic, iar Google cere ca datele colectate de SDK-uri să fie declarate
(sursa: developers.google.com/ml-kit/android-data-disclosure). Răspunsurile recomandate:

- Aplicația colectează sau partajează date? **Da** (doar prin ML Kit, nu de către aplicație)
- Tipuri de date colectate:
  - **Informații și performanța aplicației → Diagnosticare** (performanță, coduri de eroare, versiunea aplicației)
  - **Dispozitiv sau alte ID-uri** (identificatori pe instalare, folosiți pentru diagnosticare)
- Scop: **Statistici (analytics)**. Nu e necesar pentru funcționarea aplicației? Se colectează automat, deci **colectare obligatorie**.
- Partajare cu terți: **Nu** (ML Kit nu transferă datele către terți).
- Datele sunt criptate în tranzit? **Da** (ML Kit folosește HTTPS). Partajarea în rețeaua locală nu e colectare:
  documentele merg doar spre calculatorul tău, pe Wi‑Fi-ul tău, prin HTTP necriptat.
- Utilizatorii pot cere ștergerea datelor? **Da, prin dezinstalare sau ștergerea documentelor din aplicație**
- Backup-ul automat Android: **dezactivat** (allowBackup=false), documentele nu intră în backup-ul Google.

### Permisiuni în manifestul final (verificat în CI, build 73)
- `android.permission.INTERNET`: vine din componentele Google și Android folosite; aplicația nu trimite documente sau date personale. Google poate cere să o explici în formular.
- `android.permission.ACCESS_NETWORK_STATE`: verificarea rețelei pentru partajarea în rețea.
- `android.permission.POST_NOTIFICATIONS`: notificări de expirare (opționale).
- `android.permission.USE_BIOMETRIC`, `USE_FINGERPRINT`: blocarea cu amprentă (opțională).
- `android.permission.FOREGROUND_SERVICE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`: din bibliotecile folosite (de exemplu WorkManager), pentru verificarea expirărilor și curățarea copiilor temporare.
- Nu apare CAMERA: scanarea trece prin componenta Google.

## Chestionar de conținut (IARC)
Nu conține violență, conținut sexual, limbaj ofensator, droguri sau jocuri de noroc. Răspunsurile sunt negative la toate, rezultatul așteptat fiind categoria pentru toate vârstele.

## Public țintă
Adulți (18+) sau toate vârstele, dar nu special pentru copii.

## Acces la aplicație
Nu e nevoie de cont. Recenzorii pot testa direct.

## Test închis
Contul personal trebuie să aibă 12 testeri înscriși 14 zile în testul închis (vezi mesajul anterior). Dacă OM640 are deja acces de producție, nu ar trebui să mai fie nevoie.

## Lista de verificare
- [ ] Creezi aplicația SSCANER în Play Console (pachet ro.sorin.sscaner)
- [ ] Încarci `app-release.aab` din rularea CI (artefactul sscaner-aab-N) în testul închis
- [ ] Completezi politica de confidențialitate și linkul public
- [ ] Completezi formularul de siguranță a datelor și chestionarul IARC
- [ ] Adaugi iconul, grafica de prezentare și cel puțin 2 capturi
- [ ] Trimiți pentru revizuire în producție
