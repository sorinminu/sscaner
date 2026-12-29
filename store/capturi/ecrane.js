// Desenează ecranele aplicației (reconstruite după designul din cod) în store/capturi/brute/<limbă>/1..5.png,
// cu textele reale din res/values*/strings.xml și date de exemplu. Apoi rulează genereaza.js pentru cadre.
//   node store/capturi/ecrane.js && node store/capturi/genereaza.js
// Când ai capturi reale de pe telefon, pune-le în brute/<limbă>/ și sari peste acest pas.
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const root = path.join(__dirname, '..', '..');
const res = path.join(root, 'app', 'src', 'main', 'res');
const font = (n) => `data:font/ttf;base64,${fs.readFileSync(path.join(res, 'font', n)).toString('base64')}`;
const dirs = { ro: 'values-ro', en: 'values', de: 'values-de', fr: 'values-fr', it: 'values-it', es: 'values-es', pl: 'values-pl', hu: 'values-hu' };

function strings(lang) {
  const read = (d) => fs.readFileSync(path.join(res, d, 'strings.xml'), 'utf8');
  const out = { s: {}, p: {} };
  for (const raw of [read('values'), read(dirs[lang])]) {
    for (const m of raw.matchAll(/<string name="([^"]+)">([\s\S]*?)<\/string>/g)) out.s[m[1]] = m[2].replace(/\\'/g, "'");
    for (const m of raw.matchAll(/<plurals name="([^"]+)">([\s\S]*?)<\/plurals>/g)) {
      out.p[m[1]] = Object.fromEntries([...m[2].matchAll(/quantity="(\w+)">([^<]*)</g)].map((x) => [x[1], x[2]]));
    }
  }
  return out;
}

// Date de exemplu, pe limbi: foldere, documente, etichete, căutare.
const D = {
  ro: { f: ['Acte familie', 'Mașină', 'Casă', 'Garanții'], rca: 'RCA Dacia', itp: 'ITP Dacia', pass: 'Pașaport Mihai', id: 'Buletin Ana', birth: 'Certificat naștere Ioana', lic: 'Permis auto Ion', bill: 'Factură energie', rent: 'Contract chirie', fridge: 'Garanție frigider', laptop: 'Garanție laptop', inv: 'Factură laptop', q: 'garanție', tags: ['familie', 'acte'], title: 'CONTRACT DE ÎNCHIRIERE' },
  en: { f: ['Family documents', 'Car', 'Home', 'Warranties'], rca: 'Car insurance', itp: 'MOT certificate', pass: "Mike's passport", id: "Anna's ID card", birth: "Jo's birth certificate", lic: "John's driving licence", bill: 'Energy bill', rent: 'Rental agreement', fridge: 'Fridge warranty', laptop: 'Laptop warranty', inv: 'Laptop invoice', q: 'warranty', tags: ['family', 'ids'], title: 'RENTAL AGREEMENT' },
  de: { f: ['Familie', 'Auto', 'Wohnung', 'Garantien'], rca: 'Kfz-Versicherung', itp: 'TÜV-Bericht', pass: 'Reisepass Michael', id: 'Ausweis Anna', birth: 'Geburtsurkunde Lena', lic: 'Führerschein Jan', bill: 'Stromrechnung', rent: 'Mietvertrag', fridge: 'Garantie Kühlschrank', laptop: 'Garantie Laptop', inv: 'Rechnung Laptop', q: 'Garantie', tags: ['familie', 'ausweise'], title: 'MIETVERTRAG' },
  fr: { f: ['Papiers famille', 'Voiture', 'Maison', 'Garanties'], rca: 'Assurance auto', itp: 'Contrôle technique', pass: 'Passeport Michel', id: "Carte d'identité Anne", birth: 'Acte de naissance Léa', lic: 'Permis Jean', bill: "Facture d'électricité", rent: 'Contrat de location', fridge: 'Garantie frigo', laptop: 'Garantie ordinateur', inv: 'Facture ordinateur', q: 'garantie', tags: ['famille', 'papiers'], title: 'CONTRAT DE LOCATION' },
  it: { f: ['Documenti famiglia', 'Auto', 'Casa', 'Garanzie'], rca: 'Assicurazione auto', itp: 'Revisione auto', pass: 'Passaporto Marco', id: "Carta d'identità Anna", birth: 'Atto di nascita Giulia', lic: 'Patente Luca', bill: 'Bolletta luce', rent: 'Contratto di affitto', fridge: 'Garanzia frigorifero', laptop: 'Garanzia portatile', inv: 'Fattura portatile', q: 'garanzia', tags: ['famiglia', 'documenti'], title: 'CONTRATTO DI LOCAZIONE' },
  es: { f: ['Documentos familia', 'Coche', 'Casa', 'Garantías'], rca: 'Seguro del coche', itp: 'ITV', pass: 'Pasaporte Miguel', id: 'DNI Ana', birth: 'Partida de nacimiento Lucía', lic: 'Carné Juan', bill: 'Factura de la luz', rent: 'Contrato de alquiler', fridge: 'Garantía nevera', laptop: 'Garantía portátil', inv: 'Factura portátil', q: 'garantía', tags: ['familia', 'documentos'], title: 'CONTRATO DE ARRENDAMIENTO' },
  pl: { f: ['Dokumenty rodzinne', 'Samochód', 'Dom', 'Gwarancje'], rca: 'Polisa OC', itp: 'Przegląd auta', pass: 'Paszport Michała', id: 'Dowód Anny', birth: 'Akt urodzenia Zosi', lic: 'Prawo jazdy Jana', bill: 'Rachunek za prąd', rent: 'Umowa najmu', fridge: 'Gwarancja lodówki', laptop: 'Gwarancja laptopa', inv: 'Faktura za laptop', q: 'gwarancja', tags: ['rodzina', 'dokumenty'], title: 'UMOWA NAJMU' },
  hu: { f: ['Családi iratok', 'Autó', 'Otthon', 'Garanciák'], rca: 'Kötelező biztosítás', itp: 'Műszaki vizsga', pass: 'Mihály útlevele', id: 'Anna személyije', birth: 'Lili születési anyakönyve', lic: 'János jogosítványa', bill: 'Villanyszámla', rent: 'Bérleti szerződés', fridge: 'Hűtő garancia', laptop: 'Laptop garancia', inv: 'Laptop számla', q: 'garancia', tags: ['család', 'iratok'], title: 'BÉRLETI SZERZŐDÉS' },
};

const ICON = {
  search: 'M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
  add: 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z',
  more: 'M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z',
  back: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z',
  chev: 'M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z',
  close: 'M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z',
  star: 'M12 17.27 18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z',
  edit: 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a.996.996 0 0 0 0-1.41l-2.34-2.34a.996.996 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
  del: 'M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z',
  rot: 'M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z',
  up: 'M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z',
  down: 'M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6 1.41-1.41z',
  cam: 'M12 15.2a3.2 3.2 0 1 0 0-6.4 3.2 3.2 0 0 0 0 6.4zM9 2 7.17 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2h-3.17L15 2H9zm3 15c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5z',
  eye: 'M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z',
  ext: 'M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z',
  flash: 'M7 2v11h3v9l7-12h-4l4-8z',
};
const icon = (k, size = 24, color = 'currentColor') => `<svg width="${size}" height="${size}" viewBox="0 0 24 24"><path fill="${color}" d="${ICON[k]}"/></svg>`;
const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');

// Miniaturi de pagină: act de identitate, document text, factură.
function thumb(kind, w, h) {
  const line = (wd, mt = 3) => `<div style="height:${Math.max(1.5, h / 48)}px;width:${wd}%;background:#c9c4b8;margin-top:${mt}px"></div>`;
  if (kind === 'id') {
    return `<div class="pg" style="width:${w}px;height:${h}px;display:flex;align-items:center;justify-content:center;background:#fff">
      <div style="width:84%;height:${h * 0.36}px;border-radius:${w / 18}px;background:linear-gradient(135deg,#dfe7ec,#c7d3dc);display:flex;padding:${w / 16}px;box-sizing:border-box;gap:${w / 16}px">
        <div style="width:32%;background:#a9b6c0;border-radius:2px"></div><div style="flex:1">${line(90, 0)}${line(70)}${line(80)}${line(50)}</div></div></div>`;
  }
  const lines = kind === 'bill'
    ? `${line(45, h / 14)}${line(30)}<div style="height:${h / 6}px;margin-top:${h / 18}px;border-top:1px solid #c9c4b8;border-bottom:1px solid #c9c4b8"></div>${line(35, h / 14)}`
    : Array.from({ length: Math.floor(h / (w / 5.5)) }, (_, i) => line([92, 85, 95, 70, 88, 60][i % 6])).join('');
  return `<div class="pg" style="width:${w}px;height:${h}px;padding:${w / 9}px;box-sizing:border-box;background:#fff">
    <div style="height:${Math.max(3, h / 22)}px;width:55%;background:#3D4E5C;opacity:.75"></div>${lines}</div>`;
}

function page(body, opts = {}) {
  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>
@font-face { font-family: Newsreader; font-weight: 400; src: url(${font('newsreader_regular.ttf')}); }
@font-face { font-family: Newsreader; font-weight: 500; src: url(${font('newsreader_medium.ttf')}); }
@font-face { font-family: Newsreader; font-weight: 600; src: url(${font('newsreader_semibold.ttf')}); }
@font-face { font-family: Inter; font-weight: 400; src: url(${font('inter_regular.ttf')}); }
@font-face { font-family: Inter; font-weight: 500; src: url(${font('inter_medium.ttf')}); }
@font-face { font-family: Inter; font-weight: 600; src: url(${font('inter_semibold.ttf')}); }
* { box-sizing: border-box; }
html, body { margin: 0; width: 360px; height: 758px; overflow: hidden; background: ${opts.bg || '#F4F1EA'}; color: #3D4E5C; font-family: Inter; }
.status { height: 28px; display: flex; justify-content: space-between; align-items: center; padding: 0 18px; font: 500 12px Inter; color: ${opts.statusColor || '#3D4E5C'}; }
.bar { height: 56px; display: flex; align-items: center; padding: 0 4px 0 16px; gap: 4px; }
.bar h1 { flex: 1; margin: 0; font: 600 22px/28px Newsreader; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.ib { width: 44px; height: 44px; display: flex; align-items: center; justify-content: center; }
.label { font: 500 11px/14px Inter; color: #5B5850; letter-spacing: .4px; }
.title { font: 500 18px/24px Newsreader; }
.small { font: 400 12px/16px Inter; letter-spacing: .3px; color: #5B5850; }
.card { background: #F4F1EA; border: 1px solid #BDB8AB; border-radius: 12px; box-shadow: 0 1px 3px rgba(0,0,0,.12); }
.pg { box-shadow: 0 1px 4px rgba(0,0,0,.25); }
.fab { position: absolute; right: 16px; bottom: 24px; height: 56px; padding: 0 20px; border-radius: 16px; background: #3D4E5C; color: #F4F1EA;
  display: flex; align-items: center; gap: 10px; font: 500 14px Inter; box-shadow: 0 3px 8px rgba(0,0,0,.25); }
</style></head><body>
<div class="status"><span>9:41</span><span>▴ ◢ ▮</span></div>${body}</body></html>`;
}

function render(lang) {
  const { s, p } = strings(lang);
  const d = D[lang];
  const rules = new Intl.PluralRules(lang === 'en' ? 'en' : lang);
  const plural = (k, n) => {
    const forms = p[k];
    return (forms[rules.select(n)] || forms.other).replace('%d', n).replace('%1$d', n);
  };
  const today = new Date(2027, 0, 12, 9, 41);
  const plus = (n) => new Date(today.getTime() + n * 86400000);
  const ddmmyyyy = (dt) => `${String(dt.getDate()).padStart(2, '0')}.${String(dt.getMonth() + 1).padStart(2, '0')}.${dt.getFullYear()}`;
  const loc = { ro: 'ro-RO', en: 'en-GB', de: 'de-DE', fr: 'fr-FR', it: 'it-IT', es: 'es-ES', pl: 'pl-PL', hu: 'hu-HU' }[lang];
  const stamp = (dt) => new Intl.DateTimeFormat(loc, { dateStyle: 'medium', timeStyle: 'short' }).format(dt);
  const status = (n) => (n === 0 ? s.expiry_today : plural('expiry_in_days', n));

  const topHome = `<div class="bar"><h1 style="letter-spacing:2px">SSCANER</h1><div class="ib">${icon('search')}</div><div class="ib">${icon('add')}</div><div class="ib">${icon('more')}</div></div>`;

  // 2. Ecranul principal: termene apropiate, recente, foldere.
  const exp = [[d.rca, 5], [d.itp, 21], [d.pass, 28]];
  const expCards = exp.map(([n, days]) => {
    const urgent = days <= 7;
    const c = urgent ? '#410E0B' : '#3D4E5C';
    return `<div class="card" style="flex:none;width:168px;padding:12px;${urgent ? 'background:#F9DEDC;border-color:#e0b4b0' : ''}">
      <div style="font:500 12px/16px Inter;letter-spacing:.8px;color:${c};height:32px">${esc(n)}</div>
      <div style="font:600 12px/16px Inter;margin-top:4px;color:${c}">${esc(status(days))}</div>
      <div class="label" style="color:${urgent ? c : '#5B5850'}">${ddmmyyyy(plus(days))}</div></div>`;
  }).join('');
  const recents = [[d.bill, 'bill'], [d.rca, 'doc'], [d.rent, 'doc'], [d.fridge, 'bill']].map(([n, k]) =>
    `<div style="flex:none;width:88px">${thumb(k, 88, 112)}<div class="label" style="margin-top:6px;color:#3D4E5C;height:28px;overflow:hidden">${esc(n)}</div></div>`).join('');
  const folderIcon = `<svg width="36" height="28" viewBox="0 0 36 28"><path d="M2 4a2 2 0 0 1 2-2h9l3 3h16a2 2 0 0 1 2 2v17a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2z" fill="#3D4E5C"/><path d="M2 9h32v15a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2z" fill="#56687a"/></svg>`;
  const folders = d.f.map((n, i) => `<div style="display:flex;align-items:center;padding:12px 4px;border-bottom:1px solid #d9d4c8">${folderIcon}
      <div class="title" style="flex:1;margin-left:14px">${esc(n)}</div>
      <div class="label" style="background:#EAE6DC;border-radius:10px;padding:2px 8px">${[6, 5, 9, 4][i]}</div>
      <div style="margin-left:8px;color:#5B5850">${icon('chev', 20)}</div></div>`).join('');
  const s2 = page(`${topHome}
    <div style="padding:8px 16px">
      <div class="label">${esc(s.expiring_title)}</div>
      <div style="display:flex;gap:12px;padding:8px 0 14px">${expCards}</div>
      <div class="label">${esc(s.recent_title)}</div>
      <div style="display:flex;gap:12px;padding:8px 0 10px">${recents}</div>
      <div class="label" style="margin-top:8px">${esc(s.folders_title)}</div>${folders}
    </div>
    <div class="fab">${icon('cam', 22)}${esc(s.scan)}</div>`);

  // 3. Un folder cu acte: carduri cu miniaturi, termene și etichete.
  const docCard = (n, kind, pages, ageDays, expDays, fav, tags) => {
    const soon = expDays != null && expDays <= 7;
    return `<div class="card" style="padding:12px;margin-bottom:12px;display:flex;gap:12px;align-items:center">
      <div style="position:relative;width:56px;height:72px">${pages > 1 ? `<div style="position:absolute;left:4px;top:-4px">${thumb(kind, 52, 68)}</div>` : ''}<div style="position:absolute;left:0;top:0">${thumb(kind, 52, 68)}</div></div>
      <div style="flex:1;min-width:0">
        <div class="title" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(n)}</div>
        <div class="small">${esc(plural('pages_count', pages))}${esc(stamp(plus(-ageDays)))}</div>
        ${expDays != null ? `<div class="small" style="color:${soon ? '#B3261E' : '#5B5850'}">${esc(s.expires_on.replace('%1$s', ddmmyyyy(plus(expDays))))}</div>` : ''}
        ${tags ? `<div class="small" style="color:#3D4E5C">${tags.map((t) => '#' + esc(t)).join('  ')}</div>` : ''}
      </div>${fav ? `<div style="font:500 18px Newsreader">★</div>` : ''}</div>`;
  };
  const s3 = page(`<div class="bar" style="padding-left:4px"><div class="ib">${icon('back')}</div><h1>${esc(d.f[0])}</h1><div class="ib">${icon('search')}</div><div class="ib">${icon('add')}</div><div class="ib">${icon('more')}</div></div>
    <div style="padding:8px 16px">
      <div class="label" style="margin:0 0 8px">${esc(s.documents_title)}</div>
      ${docCard(d.pass, 'id', 2, 40, 28, true, d.tags)}
      ${docCard(d.id, 'id', 2, 95, 1650, true, d.tags)}
      ${docCard(d.lic, 'id', 2, 120, 2900, false, d.tags)}
      ${docCard(d.birth, 'doc', 1, 300, null, false, [d.tags[0]])}
      ${docCard(d.rent, 'doc', 4, 12, 220, false, null)}
    </div>
    <div class="fab">${icon('cam', 22)}${esc(s.scan)}</div>`);

  // 4. Căutare după textul recunoscut.
  const result = (n, folder, kind, pages, age) => `<div class="card" style="padding:12px;margin-bottom:12px;display:flex;gap:12px;align-items:center">
      ${thumb(kind, 52, 68)}<div style="flex:1;min-width:0"><div class="label">${esc(folder)}</div>
      <div class="title">${esc(n)}</div><div class="small">${esc(plural('pages_count', pages))}${esc(stamp(plus(-age)))}</div></div></div>`;
  const s4 = page(`<div class="bar"><h1 style="letter-spacing:2px">SSCANER</h1><div class="ib">${icon('close')}</div><div class="ib">${icon('star')}</div></div>
    <div style="padding:4px 16px 0">
      <div style="border:2px solid #3D4E5C;border-radius:4px;padding:8px 12px 10px;position:relative">
        <div style="position:absolute;top:-9px;left:10px;background:#F4F1EA;padding:0 4px;font:400 12px Inter;color:#3D4E5C">${esc(s.search_hint)}</div>
        <div style="font:400 17px/26px Newsreader">${esc(d.q)}<span style="display:inline-block;width:2px;height:20px;background:#3D4E5C;vertical-align:-4px;margin-left:1px"></span></div>
      </div>
      <div style="padding-top:16px">
        ${result(d.fridge, d.f[3], 'bill', 2, 64)}
        ${result(d.laptop, d.f[3], 'doc', 3, 180)}
        ${result(d.inv, d.f[2], 'bill', 1, 181)}
      </div>
    </div>`);

  // 5. Editorul de pagini: semnătură și zonă redactată.
  const sigPath = 'M8 44 C 14 20, 22 8, 26 14 C 30 22, 18 44, 22 46 C 28 48, 34 24, 40 26 C 44 28, 40 42, 46 40 C 52 38, 54 28, 58 30 C 62 33, 58 42, 64 40 C 72 36, 76 20, 82 22 C 86 24, 82 40, 88 38 C 96 34, 104 26, 112 30 C 120 34, 130 30, 144 22';
  const bigPage = `<div class="pg" style="width:248px;height:340px;background:#fff;padding:22px 20px;position:relative;margin:0 auto">
      <div style="font:600 11px Newsreader;letter-spacing:1px;color:#2b2b2b;text-align:center">${esc(d.title)}</div>
      ${Array.from({ length: 13 }, (_, i) => `<div style="height:3px;width:${[96, 90, 98, 85, 93, 70, 95, 88, 97, 80, 92, 60, 75][i]}%;background:#d2cdc2;margin-top:${i === 5 ? 14 : 9}px"></div>`).join('')}
      <div style="position:absolute;left:20px;top:150px;width:120px;height:10px;background:#111"></div>
      <div style="position:absolute;left:150px;top:167px;width:70px;height:10px;background:#111"></div>
      <svg style="position:absolute;right:18px;bottom:26px" width="150" height="60" viewBox="0 0 150 60"><path d="${sigPath}" fill="none" stroke="#1a2a6c" stroke-width="2.4" stroke-linecap="round"/></svg>
      <div style="position:absolute;right:28px;bottom:22px;width:120px;height:1px;background:#999"></div></div>`;
  const s5 = page(`<div class="bar" style="padding-left:4px"><div class="ib">${icon('back')}</div><h1 style="font-size:20px">${esc(d.rent)}</h1><div class="ib">${icon('star')}</div><div class="ib">${icon('eye')}</div><div class="ib">${icon('more')}</div></div>
    <div style="padding:12px 16px">
      <div class="card" style="padding:16px 12px 8px">
        ${bigPage}
        <div style="display:flex;align-items:center;justify-content:space-between;margin-top:12px">
          <div class="label" style="padding-left:4px">${esc(s.page_of.replace('%1$d', 1).replace('%2$d', 4))}</div>
          <div style="display:flex;color:#3D4E5C">${['up', 'down', 'rot', 'edit', 'ext', 'del'].map((k) => `<div class="ib" style="width:36px;${k === 'up' ? 'opacity:.35' : ''}">${icon(k, 22)}</div>`).join('')}</div>
        </div>
      </div>
      <div class="card" style="padding:12px;margin-top:12px;display:flex;gap:12px;align-items:center">${thumb('doc', 40, 54)}<div class="label">${esc(s.page_n.replace('%1$d', 2))}</div></div>
    </div>`);

  // 1. Scanarea: documentul detectat în cameră, cu marginile găsite automat.
  const s1 = page(`<div style="position:absolute;inset:28px 0 0 0;background:radial-gradient(ellipse at 50% 40%,#5a5148,#1d1a17 75%)">
      <div style="position:absolute;left:0;right:0;top:0;height:56px;display:flex;align-items:center;justify-content:space-between;padding:0 8px;color:#fff">
        <div class="ib">${icon('close', 24, '#fff')}</div><div class="ib">${icon('flash', 22, '#fff')}</div></div>
      <div style="position:absolute;left:58px;top:120px;width:244px;height:340px;background:#f7f5f0;transform:perspective(700px) rotateX(14deg) rotateZ(-4deg);box-shadow:0 20px 40px rgba(0,0,0,.5);padding:24px 20px">
        <div style="height:9px;width:60%;background:#3D4E5C;opacity:.8"></div>
        ${Array.from({ length: 15 }, (_, i) => `<div style="height:4px;width:${[94, 88, 97, 80, 92, 70, 96, 85, 90, 64, 95, 82, 91, 76, 50][i]}%;background:#cfc9bd;margin-top:${i === 4 || i === 10 ? 16 : 9}px"></div>`).join('')}
      </div>
      <svg style="position:absolute;left:0;top:0" width="360" height="600"><polygon points="62,108 300,98 318,470 44,478" fill="rgba(122,180,255,.18)" stroke="#8ab8ff" stroke-width="3"/>
        ${[[62, 108], [300, 98], [318, 470], [44, 478]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="7" fill="#fff" stroke="#8ab8ff" stroke-width="3"/>`).join('')}</svg>
      <div style="position:absolute;left:0;right:0;bottom:36px;display:flex;align-items:center;justify-content:space-around">
        <div style="width:46px;height:58px;border:2px solid #fff;border-radius:4px;overflow:hidden">${thumb('doc', 42, 54)}</div>
        <div style="width:74px;height:74px;border-radius:50%;border:4px solid #fff;display:flex;align-items:center;justify-content:center"><div style="width:58px;height:58px;border-radius:50%;background:#fff"></div></div>
        <div style="width:46px;height:58px"></div></div>
    </div>`, { bg: '#1d1a17', statusColor: '#fff' });

  return [s1, s2, s3, s4, s5];
}

(async () => {
  const only = process.argv[2];
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 360, height: 758 }, deviceScaleFactor: 3 });
  for (const lang of Object.keys(dirs)) {
    if (only && lang !== only) continue;
    const out = path.join(__dirname, 'brute', lang);
    fs.mkdirSync(out, { recursive: true });
    const screens = render(lang);
    for (let i = 0; i < screens.length; i++) {
      await page.setContent(screens[i], { waitUntil: 'load' });
      await page.evaluate(() => document.fonts.ready);
      await page.screenshot({ path: path.join(out, `${i + 1}.png`) });
    }
    console.log(`${lang}: ecrane gata`);
  }
  await browser.close();
})();
