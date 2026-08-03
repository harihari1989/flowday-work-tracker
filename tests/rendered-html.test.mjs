import assert from "node:assert/strict";
import { access, readFile } from "node:fs/promises";
import test from "node:test";

async function render() {
  const workerUrl = new URL("../dist/server/index.js", import.meta.url);
  workerUrl.searchParams.set("test", `${process.pid}-${Date.now()}`);
  const { default: worker } = await import(workerUrl.href);

  return worker.fetch(
    new Request("http://localhost/", { headers: { accept: "text/html" } }),
    { ASSETS: { fetch: async () => new Response("Not found", { status: 404 }) } },
    { waitUntil() {}, passThroughOnException() {} },
  );
}

test("server-renders the Flowday application shell", async () => {
  const response = await render();
  assert.equal(response.status, 200);
  assert.match(response.headers.get("content-type") ?? "", /^text\/html\b/i);

  const html = await response.text();
  assert.match(html, /<title>Flowday — Make time feel clear<\/title>/i);
  assert.match(html, /Good morning/);
  assert.match(html, /Finish launch brief/);
  assert.match(html, /Errand pipeline/);
  assert.match(html, /Local sync/);
  assert.doesNotMatch(html, /codex-preview|Your site is taking shape|react-loading-skeleton/i);
});

test("keeps planning local-first and removes starter UI", async () => {
  const page = await readFile(new URL("../app/page.tsx", import.meta.url), "utf8");
  const layout = await readFile(new URL("../app/layout.tsx", import.meta.url), "utf8");
  const manifest = await readFile(new URL("../public/manifest.webmanifest", import.meta.url), "utf8");
  const sync = await readFile(new URL("../app/local-sync.ts", import.meta.url), "utf8");

  assert.match(page, /localStorage\.setItem/);
  assert.match(page, /serviceWorker\.register/);
  assert.match(page, /SpeechRecognition/);
  assert.match(page, /makeSteps/);
  assert.match(page, /Create &amp; share capsule/);
  assert.match(sync, /crypto\.subtle\.encrypt/);
  assert.match(sync, /AES-GCM/);
  assert.match(sync, /export function mergeTasks/);
  assert.doesNotMatch(sync, /\bfetch\s*\(/);
  assert.match(layout, /Flowday — Make time feel clear/);
  assert.match(manifest, /"display": "standalone"/);
  await assert.rejects(access(new URL("../app/_sites-preview/SkeletonPreview.tsx", import.meta.url)));
});
