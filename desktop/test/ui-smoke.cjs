const { _electron: electron, expect } = require("@playwright/test");
const fs = require("node:fs/promises"),
  path = require("node:path");
(async () => {
  const dir = path.resolve(
    __dirname,
    "../../verification/desktop-smoke-" + Date.now(),
  );
  await fs.mkdir(dir, { recursive: true });
  const app = await electron.launch({
    args: [path.resolve(__dirname, ".."), `--user-data-dir=${dir}`],
    env: { ...process.env, ELECTRON_DISABLE_SECURITY_WARNINGS: "true" },
  });
  const page = await app.firstWindow();
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  await expect(
    page.getByRole("heading", { name: "Music", exact: true }),
  ).toBeVisible();
  await page.screenshot({
    path: path.resolve(__dirname, "../../verification/desktop-dark.png"),
  });
  await page.locator("#new-playlist").click();
  await page.getByLabel("Playlist name").fill("Evening collection");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await expect(page.locator("#sidebar-playlists")).toContainText(
    "Evening collection",
  );
  await page.locator('#navigation [data-route="library"]').click();
  await page.getByRole("button", { name: "Add stream URL" }).click();
  await page.getByLabel("Name", { exact: true }).fill("Community broadcaster");
  await page
    .getByLabel("HTTP(S) audio URL")
    .fill("https://example.org/audio.mp3");
  await page.getByRole("button", { name: "Add stream", exact: true }).click();
  await expect(page.locator(".track-meta")).toContainText(
    "Community broadcaster",
  );
  await page
    .getByRole("button", { name: "Like Community broadcaster", exact: true })
    .click();
  await page
    .getByRole("button", { name: "Options for Community broadcaster" })
    .click();
  await page
    .getByRole("button", { name: "Add to playlist", exact: true })
    .click();
  await page.getByRole("button", { name: "Add track", exact: true }).click();
  await page
    .locator("#content .collection-card")
    .filter({ hasText: "Evening collection" })
    .click();
  await expect(page.locator(".track-meta")).toContainText(
    "Community broadcaster",
  );
  await page
    .getByRole("button", { name: "Options for Community broadcaster" })
    .click();
  await page.getByRole("button", { name: "Add to queue", exact: true }).click();
  await page.locator("#queue-toggle").click();
  await expect(page.locator(".queue-item-title")).toContainText(
    "Community broadcaster",
  );
  await page.getByRole("button", { name: "Close queue" }).click();
  await page.locator('#navigation [data-route="settings"]').click();
  await page.getByLabel("Appearance").selectOption("light");
  await page.screenshot({
    path: path.resolve(__dirname, "../../verification/desktop-light.png"),
  });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.locator('#mobile-nav [data-route="discover"]').click();
  await page.screenshot({
    path: path.resolve(__dirname, "../../verification/mobile.png"),
  });
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > innerWidth,
  );
  if (overflow) throw Error("Mobile horizontal overflow");
  await app.close();
  const again = await electron.launch({
    args: [path.resolve(__dirname, ".."), `--user-data-dir=${dir}`],
  });
  const p2 = await again.firstWindow();
  await p2.locator('#navigation [data-route="library"]').click();
  await expect(p2.locator(".track-meta")).toContainText(
    "Community broadcaster",
  );
  await again.close();
  if (errors.length) throw Error(errors.join("\n"));
  console.log(
    "Desktop smoke passed: playlist, stream, like, queue, themes, mobile layout, persistence; no page errors.",
  );
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
