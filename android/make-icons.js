// Erzeugt die App-Symbole (res/mipmap-*/ic_launcher.png) mit Chromium.
const {chromium} = require('playwright');
const fs = require('fs');
const sizes = {mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192};
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({viewport: {width: 192, height: 192}});
  await p.setContent(`<html><body style="margin:0;background:transparent">
    <div style="width:192px;height:192px;border-radius:44px;background:linear-gradient(#bfe6ff 0 62%,#8fd16a 62%);
    display:grid;place-items:center;font-size:128px;line-height:1">🦄</div></body></html>`);
  for (const [d, s] of Object.entries(sizes)) {
    fs.mkdirSync(`${__dirname}/res/mipmap-${d}`, {recursive: true});
    await p.setViewportSize({width: 192, height: 192});
    const buf = await p.screenshot({omitBackground: true, clip: {x: 0, y: 0, width: 192, height: 192}, scale: 'css'});
    const q = await b.newPage({viewport: {width: s, height: s}});
    await q.setContent(`<body style="margin:0;background:transparent"><img style="width:${s}px;height:${s}px" src="data:image/png;base64,${buf.toString('base64')}">`);
    await q.screenshot({path: `${__dirname}/res/mipmap-${d}/ic_launcher.png`, omitBackground: true});
    await q.close();
  }
  await b.close();
})();
