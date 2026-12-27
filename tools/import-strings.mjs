// Copies the YanOS web app's interface text (yanos-next/web/lang/*.js) into Android string resources, so both
// speak with the same words in all seven languages.
//
//   node tools/import-strings.mjs ../yanos-next/web/lang
//
// Writes app/src/main/res/values*/strings_web.xml. Text that exists only in this app is in strings.xml next to it.
import { writeFileSync, mkdirSync } from "node:fs";
import { resolve, join } from "node:path";
import { pathToFileURL } from "node:url";

const dir = resolve(process.argv[2] || "../yanos-next/web/lang");
const out = resolve(new URL("..", import.meta.url).pathname, "app/src/main/res");
const LANGS = ["en", "ru", "uk", "pl", "de", "es", "zh"];
// Web-only text: installing the web app, its own update banner, drag and drop.
const SKIP = /^(ins_|install|installed$|computer$|upd_auto$|upd_ready|live_preview$|dev_drop|big_file$)/;
// Text that takes a count as its first argument: it becomes an Android plural.
const COUNTS = new Set(["usage", "apps_count", "n_files", "uploaded", "n_tracks", "dev_new_s", "n_apps", "only_for"]);

const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
  .replace(/\\/g, "\\\\").replace(/'/g, "\\'").replace(/"/g, '\\"').replace(/\n/g, "\\n").replace(/^([@?])/, "\\$1");
// A literal % must be doubled in a string that has format arguments.
const fmt = (s) => s.replace(/%(?!\d\$[sd])/g, "%%");

// The smallest whole number of each plural form (CLDR), and a fraction for "other" when no whole number has it.
function samples(lang) {
  const pr = new Intl.PluralRules(lang), got = {};
  for (const n of [...Array(201).keys(), 1000, 10000, 100000, 1000000]) { const k = pr.select(n); if (!(k in got) && n !== 0) got[k] = n; }
  if (!("other" in got)) got.other = 1.5;
  return got;
}

// Short forms some languages have; the others use the full word.
const ALIASES = { tab_settings: "settings" };
const load = async (lang) => (await import(pathToFileURL(join(dir, lang + ".js")).href)).default;
const EN = await load("en");
const KEYS = [...Object.keys(EN), ...Object.keys(ALIASES).filter((k) => !(k in EN))];

for (const lang of LANGS) {
  const T = await load(lang);
  const lines = [];
  for (const key of KEYS) {
    const v = T[key] ?? T[ALIASES[key]] ?? EN[key] ?? EN[ALIASES[key]];
    if (SKIP.test(key)) continue;
    if (typeof v === "string") { lines.push(`    <string name="${key}">${esc(v)}</string>`); continue; }
    if (COUNTS.has(key)) {
      const items = [];
      for (const [q, n] of Object.entries(samples(lang))) {
        const text = v(n, "%2$s").replace(String(n), "%1$d");   // the web writes the number as it is
        items.push(`        <item quantity="${q}">${esc(fmt(text))}</item>`);
      }
      lines.push(`    <plurals name="${key}">\n${items.join("\n")}\n    </plurals>`);
      continue;
    }
    const args = Array.from({ length: Math.max(1, v.length) }, (_, i) => `%${i + 1}$s`);
    lines.push(`    <string name="${key}">${esc(fmt(v(...args)))}</string>`);
  }
  const folder = join(out, lang === "en" ? "values" : `values-${lang}`);
  mkdirSync(folder, { recursive: true });
  writeFileSync(join(folder, "strings_web.xml"), `<?xml version="1.0" encoding="utf-8"?>
<!-- Generated from yanos-next/web/lang/${lang}.js by tools/import-strings.mjs. Change the words there, then run it again. -->
<resources>
${lines.join("\n")}
</resources>
`);
  console.log(lang, lines.length);
}
