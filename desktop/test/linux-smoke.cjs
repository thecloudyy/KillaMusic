const { chromium, expect } = require("@playwright/test");
const { spawn } = require("node:child_process");
const path = require("node:path");
const os = require("node:os");
const fs = require("node:fs/promises");

(async () => {
  const profile = await fs.mkdtemp(path.join(os.tmpdir(), "killa-linux-smoke-"));
  const executable = path.resolve(
    __dirname,
    "../../releases/KillaMusic-1.2.0-linux-x86_64.AppImage",
  );
  const port = 20000 + Math.floor(Math.random() * 20000);
  const child = spawn(
    executable,
    [
      "--appimage-extract-and-run",
      "--no-sandbox",
      `--remote-debugging-port=${port}`,
      `--user-data-dir=${path.join(profile, "profile")}`,
    ],
    {
      env: { ...process.env, APPIMAGE_EXTRACT_AND_RUN: "1" },
      stdio: ["ignore", "pipe", "pipe"],
      detached: true,
    },
  );
  let logs = "";
  child.stderr.on("data", (d) => (logs += d));
  let browser;
  try {
    for (let i = 0; i < 60; i++) {
      try {
        browser = await chromium.connectOverCDP(`http://127.0.0.1:${port}`);
        break;
      } catch {
        await new Promise((r) => setTimeout(r, 500));
      }
    }
    if (!browser) throw Error("AppImage did not open: " + logs.slice(-4000));
    const page = browser.contexts()[0].pages()[0];
    await expect(page.getByRole("heading", { name: "Music", exact: true })).toBeVisible();
    await page.locator('#navigation [data-route="settings"]').click();
    await expect(page.getByRole("heading", { name: "Settings", exact: true })).toBeVisible();
    await page.screenshot({
      path: path.resolve(__dirname, "../../verification/linux-appimage-1.2.png"),
    });
    console.log("Linux 1.2 AppImage rendered Discover and Settings under Xvfb.");
    await page.evaluate(() => window.close());
    await browser.close();
  } finally {
    try { process.kill(-child.pid, "SIGTERM"); } catch {}
    await fs.rm(profile, { recursive: true, force: true });
  }
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
