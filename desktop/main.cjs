const {
  app,
  BrowserWindow,
  ipcMain,
  dialog,
  Menu,
  protocol,
  net,
  safeStorage,
} = require("electron");
const fs = require("node:fs/promises");
const { createReadStream } = require("node:fs");
const { Readable } = require("node:stream");
const path = require("node:path");
const { pathToFileURL } = require("node:url");
const { randomUUID, createHash } = require("node:crypto");
protocol.registerSchemesAsPrivileged([
  {
    scheme: "killa-media",
    privileges: {
      standard: true,
      secure: true,
      stream: true,
      supportFetchAPI: true,
    },
  },
  { scheme: "killa-stream", privileges: { standard: true, secure: true, stream: true, supportFetchAPI: true } },
]);
app.setName("KillaMusic");
let win,
  media = {},
  writeChain = Promise.resolve();
const audioExtensions = new Set([
  ".mp3",
  ".m4a",
  ".aac",
  ".wav",
  ".flac",
  ".ogg",
  ".opus",
  ".webm",
]);
const storePath = () => path.join(app.getPath("userData"), "library-v1.json");
const mediaPath = () => path.join(app.getPath("userData"), "media-v1.json");
const asset = (name) =>
  app.isPackaged
    ? path.join(process.resourcesPath, "branding", name)
    : path.join(__dirname, "../assets/branding", name);
async function readJson(file, fallback) {
  try {
    return JSON.parse(await fs.readFile(file, "utf8"));
  } catch (e) {
    if (e.code === "ENOENT") return fallback;
    throw new Error(
      "Your saved library could not be read. Back up the data folder before repairing it.",
    );
  }
}
async function atomic(file, value) {
  await fs.mkdir(path.dirname(file), { recursive: true });
  await fs.writeFile(file + ".tmp", JSON.stringify(value, null, 2));
  await fs.rename(file + ".tmp", file);
}
function handle(channel, fn) {
  ipcMain.handle(channel, async (event, ...args) => {
    if (
      event.sender !== win?.webContents ||
      event.senderFrame !== win.webContents.mainFrame
    )
      throw new Error("Unsupported caller");
    return fn(...args);
  });
}
async function importAudio() {
  const result = await dialog.showOpenDialog(win, {
    title: "Add your music",
    properties: ["openFile", "multiSelections"],
    filters: [
      {
        name: "Audio files",
        extensions: [...audioExtensions].map((x) => x.slice(1)),
      },
    ],
  });
  if (result.canceled) return [];
  const tracks = [];
  for (const file of result.filePaths) {
    if (!audioExtensions.has(path.extname(file).toLowerCase())) continue;
    const stat = await fs.stat(file);
    if (!stat.isFile()) continue;
    const id =
      "local-" + createHash("sha256").update(file).digest("hex").slice(0, 24);
    media[id] = file;
    const name = path.basename(file, path.extname(file));
    const split = name.indexOf(" - ");
    tracks.push({
      id,
      title: split < 0 ? name : name.slice(split + 3),
      author: split < 0 ? "Local audio" : name.slice(0, split),
      source: "local",
      url: `killa-media://audio/${id}`,
      duration: 0,
      format: path.extname(file).slice(1).toUpperCase(),
    });
  }
  await atomic(mediaPath(), media);
  return tracks;
}
async function radioSearch({ query = "", tag = "", popular = false } = {}) {
  if (typeof query !== "string" || typeof tag !== "string")
    throw new Error("Invalid search");
  const params = new URLSearchParams({
    limit: "60",
    hidebroken: "true",
    order: popular ? "votes" : "clickcount",
    reverse: "true",
    is_https: "true",
  });
  if (query.trim()) params.set("name", query.trim().slice(0, 200));
  if (tag) params.set("tag", tag.slice(0, 80));
  let failure;
  for (const host of [
    "de1.api.radio-browser.info",
    "nl1.api.radio-browser.info",
    "at1.api.radio-browser.info",
  ]) {
    try {
      const res = await net.fetch(
        `https://${host}/json/stations/search?${params}`,
        {
          headers: { "User-Agent": "KillaMusic/1.1.0" },
          signal: AbortSignal.timeout(12000),
        },
      );
      if (!res.ok)
        throw new Error(`Radio directory returned HTTP ${res.status}`);
      const list = await res.json();
      if (!Array.isArray(list))
        throw new Error("Invalid station directory response");
      return list
        .filter((s) => s.stationuuid && /^https?:\/\//.test(s.url_resolved))
        .map((s) => ({
          id: "radio-" + s.stationuuid,
          title: s.name.trim(),
          author: [s.country, s.codec, s.bitrate ? `${s.bitrate} kbps` : null]
            .filter(Boolean)
            .join(" · "),
          source: "radio",
          url: s.url_resolved,
          artwork: /^https:\/\//.test(s.favicon) ? s.favicon : "",
          tags: s.tags,
          duration: 0,
        }));
    } catch (e) {
      failure = e;
    }
  }
  throw new Error(
    "The radio directory is unavailable. Check your connection or listen to your local library. " +
      (failure?.message || ""),
  );
}
function createWindow() {
  win = new BrowserWindow({
    width: 1400,
    height: 940,
    minWidth: 360,
    minHeight: 640,
    backgroundColor: "#0c1526",
    title: "KillaMusic",
    icon: asset("icon.png"),
    show: false,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });
  win.webContents.setWindowOpenHandler(() => ({ action: "deny" }));
  win.webContents.on("will-navigate", (event, url) => {
    if (url !== pathToFileURL(path.join(__dirname, "src/index.html")).href)
      event.preventDefault();
  });
  win.webContents.session.setPermissionRequestHandler(
    (_wc, _permission, callback) => callback(false),
  );
  win.once("ready-to-show", () => win.show());
  win.loadFile(path.join(__dirname, "src/index.html"));
  const send = (action) => win?.webContents.send("menu-action", action);
  Menu.setApplicationMenu(
    Menu.buildFromTemplate([
      {
        label: "File",
        submenu: [
          {
            label: "Add audio files…",
            accelerator: "CmdOrCtrl+O",
            click: () => send("import"),
          },
          { type: "separator" },
          { role: "quit" },
        ],
      },
      {
        label: "Playback",
        submenu: [
          {
            label: "Play / pause",
            accelerator: "MediaPlayPause",
            click: () => send("toggle"),
          },
          {
            label: "Next",
            accelerator: "MediaNextTrack",
            click: () => send("next"),
          },
          {
            label: "Previous",
            accelerator: "MediaPreviousTrack",
            click: () => send("previous"),
          },
        ],
      },
      {
        label: "View",
        submenu: [
          { role: "togglefullscreen" },
          { role: "zoomIn" },
          { role: "zoomOut" },
          { role: "resetZoom" },
        ],
      },
      {
        label: "Help",
        submenu: [{ label: "About KillaMusic", click: () => send("settings") }],
      },
    ]),
  );
}
app.whenReady().then(async () => {
  media = await readJson(mediaPath(), {});
  protocol.handle("killa-media", async (request) => {
    const id = new URL(request.url).pathname.slice(1);
    const file = media[id];
    if (!file)
      return new Response("Audio file is not in your library", { status: 404 });
    try {
      const stat = await fs.stat(file);
      let start = 0,
        end = stat.size - 1,
        status = 200;
      const range = request.headers.get("Range");
      if (range) {
        const match = /^bytes=(\d*)-(\d*)$/.exec(range);
        if (!match) return new Response(null, { status: 416 });
        if (!match[1]) start = Math.max(0, stat.size - Number(match[2]));
        else start = Number(match[1]);
        if (match[1] && match[2]) end = Math.min(end, Number(match[2]));
        if (start > end || start >= stat.size)
          return new Response(null, {
            status: 416,
            headers: { "Content-Range": `bytes */${stat.size}` },
          });
        status = 206;
      }
      const types = {
        ".wav": "audio/wav",
        ".mp3": "audio/mpeg",
        ".m4a": "audio/mp4",
        ".aac": "audio/aac",
        ".flac": "audio/flac",
        ".ogg": "audio/ogg",
        ".opus": "audio/ogg",
        ".webm": "audio/webm",
      };
      const headers = {
        "Content-Length": String(end - start + 1),
        "Accept-Ranges": "bytes",
        "Content-Type":
          types[path.extname(file).toLowerCase()] || "application/octet-stream",
      };
      if (status === 206)
        headers["Content-Range"] = `bytes ${start}-${end}/${stat.size}`;
      return new Response(
        request.method === "HEAD"
          ? null
          : Readable.toWeb(createReadStream(file, { start, end })),
        { status, headers },
      );
    } catch {
      return new Response(
        "The file moved or is unavailable. Import it again.",
        { status: 404 },
      );
    }
  });
  handle("load", () => readJson(storePath(), null));
  handle("save", (state) => {
    if (!state || JSON.stringify(state).length > 20_000_000)
      throw new Error("Library is too large");
    writeChain = writeChain
      .catch(() => {})
      .then(() => atomic(storePath(), state));
    return writeChain;
  });
  handle("import-audio", importAudio);
  require('./music-features.cjs').installMusicFeatures({app, net, protocol, handle, dialog, getWindow:()=>win});
  require('./integrations.cjs').installIntegrations({app, net, safeStorage, handle});
  handle("radio-search", radioSearch);
  handle("backup-export", async (state) => {
    const r = await dialog.showSaveDialog(win, {
      title: "Back up your library",
      defaultPath: "KillaMusic-library.json",
      filters: [{ name: "KillaMusic library", extensions: ["json"] }],
    });
    if (r.canceled) return false;
    await fs.writeFile(
      r.filePath,
      JSON.stringify(
        { format: "killamusic-library", version: 1, state },
        null,
        2,
      ),
    );
    return true;
  });
  handle("backup-import", async () => {
    const r = await dialog.showOpenDialog(win, {
      title: "Restore a KillaMusic library",
      filters: [{ name: "KillaMusic library", extensions: ["json"] }],
      properties: ["openFile"],
    });
    if (r.canceled) return null;
    const st = await fs.stat(r.filePaths[0]);
    if (st.size > 20_000_000) throw new Error("Backup exceeds 20 MB");
    const data = JSON.parse(await fs.readFile(r.filePaths[0], "utf8"));
    if (
      data.format !== "killamusic-library" ||
      data.version !== 1 ||
      !data.state
    )
      throw new Error("This is not a supported KillaMusic backup");
    return data.state;
  });
  handle("branding", async (name) => {
    if (!["bird-blue.png", "bird-white.png"].includes(name)) return null;
    return (
      "data:image/png;base64," +
      (await fs.readFile(asset(name))).toString("base64")
    );
  });
  createWindow();
  app.on("activate", () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});
app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});
