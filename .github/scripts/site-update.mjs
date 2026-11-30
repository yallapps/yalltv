// Updates yallapps.github.io after a release (called by .github/workflows/release.yml).
//   node .github/scripts/site-update.mjs <site-folder>
// Env: APP, APP_NAME, RELEASES_REPO, TAG, V (version), CODE (versionCode), CHANNEL (stable | beta),
//      STATS_ENDPOINT (optional GoatCounter /count URL: short links count each download, without cookies or IP address).
// Writes into <site>/<APP>/:
//   beta.json     always (test channel: the newest build, stable or rc)
//   latest.json   stable builds only (read by the app and by the download page)
//   android/      a page that redirects to the APK of the latest stable build
import { readFileSync, writeFileSync, mkdirSync, existsSync } from "node:fs";
import { join } from "node:path";

const site = process.argv[2];
const { APP, APP_NAME, RELEASES_REPO, TAG, V, CODE, CHANNEL } = process.env;
for (const [k, v] of Object.entries({ site, APP, APP_NAME, RELEASES_REPO, TAG, V, CODE, CHANNEL })) {
  if (!v) throw new Error(`${k} missing`);
}

const dir = join(site, APP);
mkdirSync(dir, { recursive: true });

const sums = Object.fromEntries(
  readFileSync("dist/SHA256SUMS.txt", "utf8").trim().split("\n").map((l) => {
    const [hash, name] = l.trim().split(/\s+\*?/);
    return [name, hash];
  }),
);
const asset = (name) => {
  if (!sums[name]) throw new Error(`${name} missing from SHA256SUMS.txt`);
  return { name, url: `https://github.com/${RELEASES_REPO}/releases/download/${TAG}/${name}`, sha256: sums[name] };
};

// Notes: this version's section of CHANGELOG.md.
const base = V.replace(/-rc\d+$/, "");
const section = [];
let inside = false;
for (const line of readFileSync("CHANGELOG.md", "utf8").split(/\r?\n/)) {
  if (line.startsWith("## ")) {
    if (inside) break;
    inside = line.replace(/^## \[?/, "").split(/[\]\s]/)[0] === base;
    continue;
  }
  if (inside) section.push(line);
}

// minSupportedVersionCode is carried over; raise it by hand in the site to force an update.
const latestPath = join(dir, "latest.json");
const previous = existsSync(latestPath) ? JSON.parse(readFileSync(latestPath, "utf8")) : {};

const manifest = {
  app: APP,
  name: APP_NAME,
  channel: CHANNEL,
  version: V,
  versionCode: Number(CODE),
  minSupportedVersionCode: previous.minSupportedVersionCode ?? 0,
  published: new Date().toISOString(),
  releaseUrl: `https://github.com/${RELEASES_REPO}/releases/tag/${TAG}`,
  assets: { universal: asset(`${APP}-${V}.apk`) },
  notes: section.join("\n").trim(),
};

const write = (path, data) => writeFileSync(path, typeof data === "string" ? data : JSON.stringify(data, null, 2) + "\n");
write(join(dir, "beta.json"), manifest);

// Short links for TVs (typed in the Downloader app): a page that redirects to an APK. With STATS_ENDPOINT set, the
// page first counts the download (path, country, system; no cookie, no IP address), skipped with Do Not Track / GPC.
const STATS = (process.env.STATS_ENDPOINT || "").trim();
const redirect = (path, url, label) => {
  mkdirSync(join(dir, path), { recursive: true });
  const go = STATS
    ? `(function () {
  var url = ${JSON.stringify(url)}, done = false;
  function go() { if (!done) { done = true; location.replace(url); } }
  if (navigator.doNotTrack === "1" || navigator.globalPrivacyControl === true) return go();
  var img = new Image();
  img.onload = img.onerror = go;
  img.src = ${JSON.stringify(STATS)} + "?p=" + encodeURIComponent(${JSON.stringify(`/${APP}/${path}/download`)}) +
    "&t=" + encodeURIComponent(${JSON.stringify(`${label} download`)}) + "&e=true&rnd=" + Math.random().toString(36).slice(2);
  setTimeout(go, 800);
})();`
    : `location.replace(${JSON.stringify(url)})`;
  write(join(dir, path, "index.html"), `<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex">
<title>${label} — Download</title>
<meta http-equiv="refresh" content="${STATS ? 2 : 0}; url=${url}">
<link rel="canonical" href="${url}">
</head><body>
<p>Downloading ${label}… <a href="${url}">Click here if it doesn't start</a>.</p>
<script>${go}</script>
</body></html>
`);
};

// <site>/<app>/beta/ -> the newest build, stable or test.
redirect("beta", manifest.assets.universal.url, `${APP_NAME} beta`);

if (CHANNEL === "stable") {
  write(latestPath, manifest);
  // <site>/<app>/android/ -> APK of the latest stable build (permanent link).
  redirect("android", `https://github.com/${RELEASES_REPO}/releases/latest/download/${APP}.apk`, APP_NAME);
}

console.log(JSON.stringify(manifest, null, 2));
