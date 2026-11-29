const { _electron: electron, expect } = require("@playwright/test");
const fs = require("node:fs/promises"),
  path = require("node:path"),
  crypto = require("node:crypto");
(async () => {
  const dir = path.resolve(
    __dirname,
    "../../verification/audio-smoke-" + Date.now(),
  );
  await fs.mkdir(dir, { recursive: true });
  const file = path.join(dir, "Verification tone.wav"),
    rate = 44100,
    seconds = 8,
    b = Buffer.alloc(44 + rate * seconds * 2);
  b.write("RIFF", 0);
  b.writeUInt32LE(b.length - 8, 4);
  b.write("WAVEfmt ", 8);
  b.writeUInt32LE(16, 16);
  b.writeUInt16LE(1, 20);
  b.writeUInt16LE(1, 22);
  b.writeUInt32LE(rate, 24);
  b.writeUInt32LE(rate * 2, 28);
  b.writeUInt16LE(2, 32);
  b.writeUInt16LE(16, 34);
  b.write("data", 36);
  b.writeUInt32LE(b.length - 44, 40);
  for (let i = 0; i < rate * seconds; i++)
    b.writeInt16LE(
      Math.round(Math.sin((i * 2 * Math.PI * 440) / rate) * 400),
      44 + i * 2,
    );
  await fs.writeFile(file, b);
  const id =
    "local-" +
    crypto.createHash("sha256").update(file).digest("hex").slice(0, 24);
  await fs.writeFile(
    path.join(dir, "media-v1.json"),
    JSON.stringify({ [id]: file }),
  );
  await fs.writeFile(
    path.join(dir, "library-v1.json"),
    JSON.stringify({
      tracks: [
        {
          id,
          title: "Playback verification tone",
          author: "Generated test fixture",
          url: `killa-media://audio/${id}`,
          source: "local",
          duration: 8,
        },
      ],
    }),
  );
  const app = await electron.launch({
    args: [path.resolve(__dirname, ".."), `--user-data-dir=${dir}`],
  });
  const page = await app.firstWindow();
  await page.locator('#navigation [data-route="library"]').click();
  await page
    .getByRole("button", {
      name: "Play Playback verification tone",
      exact: true,
    })
    .click();
  await expect
    .poll(() => page.locator("#audio").evaluate((a) => a.currentTime))
    .toBeGreaterThan(0.5);
  await page.locator("#play").click();
  await expect
    .poll(() => page.locator("#audio").evaluate((a) => a.paused))
    .toBe(true);
  await page.locator("#seek").fill("50");
  await expect
    .poll(() => page.locator("#audio").evaluate((a) => a.currentTime))
    .toBeGreaterThan(3.5);
  await page.locator("#play").click();
  await expect
    .poll(() => page.locator("#audio").evaluate((a) => a.paused))
    .toBe(false);
  await page.locator('#navigation [data-route="radio"]').click();
  await expect(page.locator(".track-row").first()).toBeVisible({
    timeout: 45000,
  });
  const stations = await page.locator(".track-row").count();
  await page.locator(".row-play").first().click();
  let live = false;
  try {
    await expect
      .poll(() => page.locator("#audio").evaluate((a) => a.currentTime), {
        timeout: 20000,
      })
      .toBeGreaterThan(0.2);
    live = true;
  } catch {}
  console.log(
    JSON.stringify({
      localPlayback: true,
      pauseResume: true,
      seek: true,
      stations,
      firstStationLivePlayback: live,
    }),
  );
  await app.close();
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
