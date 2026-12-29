// Generează capturile pentru Google Play (1080×1920) din capturile reale ale aplicației.
//
// 0. Fără capturi reale: node store/capturi/ecrane.js desenează ecranele aplicației în brute/<limbă>/.
// 1. Pune capturile de pe telefon în store/capturi/brute/1.png … 5.png (aceleași pentru toate limbile)
//    sau în store/capturi/brute/<limbă>/1.png … 5.png (de exemplu brute/de/2.png), dacă vrei aplicația în limba respectivă.
//    Ordinea: 1 scanare, 2 „Documente cu termen apropiat”, 3 lista de documente, 4 căutare, 5 editorul de pagini.
// 2. Rulează din rădăcina proiectului: node store/capturi/genereaza.js
// 3. Rezultatul: store/capturi/gata/<limbă>/1.png … 5.png
//
// Textele vin din store/capturi/texte.json. Fără o captură, cadrul are un spațiu gol marcat, ca să vezi aranjarea.
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const dir = __dirname;
const fonts = path.join(dir, '..', '..', 'app', 'src', 'main', 'res', 'font');
const texts = JSON.parse(fs.readFileSync(path.join(dir, 'texte.json'), 'utf8'));
const only = process.argv[2]; // opțional: o singură limbă, de exemplu „ro”

const dataUrl = (file) => `data:${file.endsWith('.png') ? 'image/png' : 'image/jpeg'};base64,${fs.readFileSync(file).toString('base64')}`;
const font = (name) => dataUrl(path.join(fonts, name)).replace('image/jpeg', 'font/ttf');
const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');

function shot(lang, n) {
  for (const ext of ['png', 'jpg']) {
    for (const f of [path.join(dir, 'brute', lang, `${n}.${ext}`), path.join(dir, 'brute', `${n}.${ext}`)]) {
      if (fs.existsSync(f)) return dataUrl(f);
    }
  }
  return null;
}

function html(title, sub, img, n) {
  // Fundal alternant: hârtie deschisă și ardezie, ca în aplicație.
  const dark = n % 2 === 0;
  const bg = dark ? '#3D4E5C' : '#F4F1EA';
  const ink = dark ? '#F4F1EA' : '#1F1D1A';
  const soft = dark ? '#C9D1D6' : '#5B5850';
  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>
@font-face { font-family: Newsreader; src: url(${font('newsreader_semibold.ttf')}); }
@font-face { font-family: Inter; src: url(${font('inter_medium.ttf')}); }
html, body { margin: 0; width: 1080px; height: 1920px; overflow: hidden; background: ${bg}; }
.t { position: absolute; top: 110px; left: 90px; right: 90px; text-align: center; }
h1 { font: 600 84px/1.08 Newsreader, serif; color: ${ink}; margin: 0; letter-spacing: -1px; text-wrap: balance; }
p { font: 500 40px/1.3 Inter, sans-serif; color: ${soft}; margin: 28px 0 0; text-wrap: balance; }
.phone { position: absolute; left: 50%; top: 520px; width: 760px; height: 1560px; transform: translateX(-50%);
  border-radius: 64px; background: #111; padding: 18px; box-sizing: border-box; box-shadow: 0 30px 80px rgba(0,0,0,.28); }
.screen { width: 100%; height: 100%; border-radius: 48px; overflow: hidden; background: #ddd8cc;
  display: flex; align-items: center; justify-content: center; font: 500 34px Inter, sans-serif; color: #7a756a; }
.screen img { width: 100%; height: 100%; object-fit: cover; object-position: top; }
</style></head><body>
<div class="t"><h1>${esc(title)}</h1><p>${esc(sub)}</p></div>
<div class="phone"><div class="screen">${img ? `<img src="${img}">` : `captura ${n}`}</div></div>
</body></html>`;
}

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
  for (const [lang, t] of Object.entries(texts)) {
    if (only && lang !== only) continue;
    const out = path.join(dir, 'gata', lang);
    fs.mkdirSync(out, { recursive: true });
    for (let i = 0; i < t.shots.length; i++) {
      const [title, sub] = t.shots[i];
      await page.setContent(html(title, sub, shot(lang, i + 1), i + 1), { waitUntil: 'load' });
      await page.evaluate(() => document.fonts.ready);
      await page.screenshot({ path: path.join(out, `${i + 1}.png`) });
    }
    console.log(`${lang}: ${t.shots.length} capturi`);
  }
  await browser.close();
})();
