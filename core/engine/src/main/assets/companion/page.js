// Runs inside web pages, in both engines. Plain functions, no globals left behind in WebView.

const AD_SELECTORS = [
  "ins.adsbygoogle", "[id^='google_ads_']", "[id^='div-gpt-ad']", "[id^='taboola-']",
  ".OUTBRAIN", "amp-ad", "iframe[src*='doubleclick.net']", "iframe[src*='googlesyndication.com']",
];

function activIsLight() {
  for (const el of [document.body, document.documentElement]) {
    const rgba = el && getComputedStyle(el).backgroundColor.match(/[\d.]+/g);
    if (!rgba || (rgba.length === 4 && Number(rgba[3]) === 0)) continue; // transparent
    return 0.299 * rgba[0] + 0.587 * rgba[1] + 0.114 * rgba[2] > 128;
  }
  return true; // no background set means a white page
}

function activApply(style) {
  // Remove our previous styles first, so the page's own colours are measured.
  const marker = "--activ-style";
  document.getElementById(marker)?.remove();
  if (!style.useTag) {
    document.adoptedStyleSheets = [...document.adoptedStyleSheets]
      .filter((sheet) => !sheet.cssRules[0]?.cssText.includes(marker));
  }

  let css = `:root { ${marker}: 1 }`;
  if (style.hideAds) css += `${AD_SELECTORS.join(",")} { display: none !important }`;
  if (style.forceDark && activIsLight()) {
    const flip = "filter: invert(1) hue-rotate(180deg) !important";
    css += `html { background: #fff !important; filter: invert(.9) hue-rotate(180deg) !important }
            img, video, canvas, iframe, svg image { ${flip} }`;
  }

  if (style.useTag) { // Gecko extension: allowed to add a <style> tag anywhere
    const tag = document.createElement("style");
    tag.id = marker;
    tag.textContent = css;
    document.documentElement.append(tag);
  } else { // WebView: many sites forbid <style> tags, but not constructed sheets
    const sheet = new CSSStyleSheet();
    sheet.replaceSync(css);
    document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet];
  }
}

function activArticle() {
  // Readability changes the document it reads, so give it a copy.
  const article = new Readability(document.cloneNode(true), { serializer: (el) => el }).parse();
  if (!article) return null;
  const tags = "h1,h2,h3,h4,p,li,pre,blockquote";
  const blocks = [...article.content.querySelectorAll(tags)]
    .filter((el) => !el.querySelector(tags)) // keep only the innermost blocks
    .map((el) => ({ tag: el.tagName.toLowerCase(), text: el.textContent.trim() }))
    .filter((b) => b.text);
  if (!blocks.length) return null;
  return JSON.stringify({ title: article.title || document.title, byline: article.byline || "", blocks });
}