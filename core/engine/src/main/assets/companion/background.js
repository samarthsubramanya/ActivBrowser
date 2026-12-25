// The ad blocker for GeckoView. The app sends the rules; this file applies them.

let rules = { hosts: new Set(), off: new Set(), enabled: false };
let rulesArrived;
const ready = new Promise((resolve) => { rulesArrived = resolve; });

const app = browser.runtime.connectNative("browser");
app.onMessage.addListener((message) => {
  rules = { hosts: new Set(message.hosts), off: new Set(message.off), enabled: message.enabled };
  rulesArrived();
});

function hostOf(url) {
  try { return new URL(url).hostname; } catch { return ""; }
}

function isListed(host) {
  for (let part = host; part; part = part.slice(part.indexOf(".") + 1)) {
    if (rules.hosts.has(part)) return true;
    if (!part.includes(".")) return false;
  }
  return false;
}

browser.webRequest.onBeforeRequest.addListener(
  async (request) => {
    if (request.type === "main_frame") return {};
    await ready; // hold the first requests until the rules are here
    if (!rules.enabled) return {};

    // For a request inside a frame, the last ancestor is the page you see.
    const ancestors = request.frameAncestors || [];
    const page = hostOf(ancestors.length ? ancestors[ancestors.length - 1].url : request.documentUrl);
    const host = hostOf(request.url);
    const firstParty = host === page || host.endsWith("." + page);
    if (!page || firstParty || rules.off.has(page) || !isListed(host)) return {};

    app.postMessage({ type: "blocked", page });
    return { cancel: true };
  },
  { urls: ["<all_urls>"] },
  ["blocking"],
);