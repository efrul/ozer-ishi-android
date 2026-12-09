// תצוגה מקדימה של SVG או HTML כ-PNG (ל-ImageMagick כאן אין SVG). Playwright ו-Chromium מותקנים מראש.
// הפעלה: node render.js <קובץ svg/html, נתיב מלא> <פלט.png> [רוחב] [גובה]
const { chromium } = require('playwright');
(async () => {
  const w = parseInt(process.argv[4] || '432', 10), h = parseInt(process.argv[5] || String(w), 10);
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: w, height: h } });
  await p.goto('file://' + process.argv[2]);
  await p.screenshot({ path: process.argv[3], omitBackground: true });
  await b.close();
})();
