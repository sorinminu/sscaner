# Fișa pentru Google Play Console — SSCANER

## Date generale
- **Nume aplicație:** SSCANER
- **Pachet:** ro.sorin.sscaner
- **Limbă implicită:** Română
- **Tip:** Aplicație (nu joc)
- **Gratuită:** Da
- **Reclame:** Nu

## Descriere scurtă (max 80 caractere)
Scanează documente în PDF, cu decupare automată. Fără cont, fără internet.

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
- backup și restaurare
- blocare cu amprenta sau codul telefonului
- temă luminoasă sau întunecată

Confidențialitate: documentele rămân pe telefonul tău. Aplicația nu cere cont și nu trimite nimic pe internet.

## Grafică
- Iconă 512×512: store/icon-512.png
- Grafică de prezentare 1024×500: store/feature-graphic-1024x500.png
- Capturi de ecran: minim 2, de pe telefon (făcute de tine: scanare, listă cu foldere, editor de pagini, setări)

## Politica de confidențialitate
Ai nevoie de un link public către store/politica-confidentialitate.md (politica e completată cu nume, dată și email). Repo-ul e privat, deci linkul nu poate fi din GitHub Pages fără plan plătit. Varianta gratuită: un gist public cu textul politicii.

## Formularul „Siguranța datelor”
- Aplicația colectează date? **Nu**
- Aplicația partajează date cu terți? **Nu**
- Datele sunt criptate în tranzit? **Nu se aplică** (aplicația nu trimite date)
- Utilizatorii pot cere ștergerea datelor? **Da, prin dezinstalare sau ștergerea documentelor din aplicație**
- Permisiuni în manifestul final (verificat în CI): USE_BIOMETRIC, USE_FINGERPRINT, ACCESS_NETWORK_STATE și INTERNET. Nu apare CAMERA. INTERNET vine din bibliotecile adăugate (nu din codul aplicației), iar codul SSCANER nu trimite niciun document sau date pe rețea. Răspunsurile de mai sus rămân valabile, dar Google poate cere să explici permisiunea INTERNET în formular.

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
