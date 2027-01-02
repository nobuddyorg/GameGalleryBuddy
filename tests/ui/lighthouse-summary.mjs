// Lighthouse CI's scores as a markdown table for the job summary; lighthouserc.json's `assert` is the gate.
import { appendFile, readFile } from "node:fs/promises";

const MANIFEST = "lighthouse-reports/manifest.json";

const score = (value) =>
  Number.isFinite(value) ? String(Math.round(value * 100)) : "n/a";

async function pageRow({ url, jsonPath, summary }) {
  const { audits } = JSON.parse(await readFile(jsonPath, "utf8"));
  const cells = [
    new URL(url).pathname,
    score(summary.performance),
    score(summary.accessibility),
    score(summary["best-practices"]),
    score(summary.seo),
    audits["largest-contentful-paint"]?.displayValue ?? "n/a",
    audits["total-blocking-time"]?.displayValue ?? "n/a",
    audits["cumulative-layout-shift"]?.displayValue ?? "n/a",
  ];
  return `| ${cells.join(" | ")} |`;
}

const manifest = JSON.parse(await readFile(MANIFEST, "utf8"));
// The median run of each page, the one the assertions judge.
const medianRuns = manifest.filter((entry) => entry.isRepresentativeRun);
const rows = await Promise.all(medianRuns.map(pageRow));
const table = [
  "## 🔦 Lighthouse CI",
  "",
  "Scores are 0-100. Full HTML reports: the `ui-quality-reports` artifact.",
  "",
  "| Page | Performance | Accessibility | Best practices | SEO | LCP | TBT | CLS |",
  "|---|---|---|---|---|---|---|---|",
  ...rows,
  "",
].join("\n");

if (process.env.GITHUB_STEP_SUMMARY)
  await appendFile(process.env.GITHUB_STEP_SUMMARY, table);
else console.log(table);
