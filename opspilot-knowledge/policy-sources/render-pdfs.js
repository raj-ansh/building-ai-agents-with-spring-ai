// Renders the policy HTML files in this folder to the PDFs that OpsPilot
// ingests (src/main/resources/policies). You need this only if you change a
// policy. Needs Node.js, puppeteer-core and a local Chrome or Edge:
//   npm install puppeteer-core
//   CHROME_PATH="/path/to/chrome" node render-pdfs.js
const fs = require('fs');
const path = require('path');
const puppeteer = require('puppeteer-core');

const chrome = process.env.CHROME_PATH
  || 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const out = path.join(__dirname, '..', 'src', 'main', 'resources', 'policies');

(async () => {
  fs.mkdirSync(out, { recursive: true });
  const browser = await puppeteer.launch({ executablePath: chrome });
  for (const file of fs.readdirSync(__dirname)) {
    if (!file.endsWith('.html')) {
      continue;
    }
    const page = await browser.newPage();
    const url = 'file:///' + path.join(__dirname, file).replace(/\\/g, '/');
    await page.goto(url, { waitUntil: 'networkidle0' });
    const pdf = path.join(out, file.replace(/\.html$/, '.pdf'));
    await page.pdf({ path: pdf, preferCSSPageSize: true });
    await page.close();
    console.log('Wrote', path.relative(process.cwd(), pdf));
  }
  await browser.close();
})();
