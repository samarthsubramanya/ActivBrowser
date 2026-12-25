// Runs in every page in GeckoView and connects the app to page.js.

const app = browser.runtime.connectNative("browser");
app.onMessage.addListener((message) => {
  if (message.type === "style") activApply({ ...message, useTag: true });
  if (message.type === "article") app.postMessage({ type: "article", json: activArticle() });
});