"use strict";
const $ = (id) => document.getElementById(id),
  audio = $("audio");
const paths = {
  compass:
    '<circle cx="12" cy="12" r="9"/><path d="m16 8-2.5 5.5L8 16l2.5-5.5Z"/>',
  search: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 4 4"/>',
  library: '<path d="M4 4v16M9 4v16M15 5l5 14M3 20h18"/>',
  heart:
    '<path d="M20.8 5.5a5.5 5.5 0 0 0-7.8 0L12 6.6l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 22l8.8-8.7a5.5 5.5 0 0 0 0-7.8Z" transform="translate(1 -1) scale(.9)"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  settings:
    '<path d="m9 3-.5 3-2.5 1-2.5-1-2 3 2 2v3l-2 2 2 3 2.5-1 2.5 1 .5 3h4l.5-3 2.5-1 2.5 1 2-3-2-2v-3l2-2-2-3-2.5 1-2.5-1L13 3Z"/><circle cx="11" cy="12.5" r="3"/>',
  play: '<path d="m8 5 11 7-11 7Z"/>',
  pause: '<path d="M8 5h2v14H8zM14 5h2v14h-2z"/>',
  next: '<path d="m5 5 10 7-10 7ZM19 5v14"/>',
  previous: '<path d="m19 5-10 7 10 7ZM5 5v14"/>',
  shuffle:
    '<path d="M3 6h3c4 0 7 12 11 12h4m-4-4 4 4-4 4M3 18h3c2 0 3-2 5-6s4-6 6-6h4m-4-4 4 4-4 4"/>',
  repeat: '<path d="M19 7H5l3-3M5 7 8 10M5 17h14l-3 3m3-3-3-3M3 11v2m18-2v2"/>',
  queue: '<path d="M4 5h16M4 10h16M4 15h10m3 0 4 3-4 3Z"/>',
  volume:
    '<path d="M3 9h4l5-4v14l-5-4H3Zm13-1c3 2 3 6 0 8m3-11c5 4 5 10 0 14"/>',
  mute: '<path d="M3 9h4l5-4v14l-5-4H3Zm13 1 5 5m0-5-5 5"/>',
  music:
    '<path d="M9 18V5l11-2v13M9 8l11-2"/><ellipse cx="6" cy="18" rx="3" ry="3"/><ellipse cx="17" cy="16" rx="3" ry="3"/>',
  radio:
    '<rect x="3" y="8" width="18" height="13" rx="3"/><circle cx="9" cy="14.5" r="3"/><path d="M16 12h2m-2 4h2M5 8l14-6"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  arrow: '<path d="M5 12h14m-5-5 5 5-5 5"/>',
  more: '<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>',
  close: '<path d="m6 6 12 12M6 18 18 6"/>',
  folder:
    '<path d="M3 7V5a2 2 0 0 1 2-2h5l3 4h6a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/>',
  check: '<path d="m5 12 4 4L20 5"/>',
  download: '<path d="M12 3v12m-4-4 4 4 4-4M4 17v4h16v-4"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6m0-10v.1"/>',
  up: '<path d="m5 15 7-7 7 7"/>',
  down: '<path d="m5 9 7 7 7-7"/>',
  trash: '<path d="M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7m4-7v7"/>',
};
const icon = (name) =>
  `<svg viewBox="0 0 24 24" aria-hidden="true" class="${name}">${paths[name] || paths.music}</svg>`;
const escape = (s) =>
  String(s ?? "").replace(
    /[&<>"']/g,
    (c) =>
      ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[
        c
      ],
  );
const time = (s) =>
  !Number.isFinite(s)
    ? "0:00"
    : `${Math.floor(Math.max(0, s) / 60)}:${String(Math.floor(Math.max(0, s) % 60)).padStart(2, "0")}`;
const queue = new KillaModel.Queue();
let state = KillaModel.cleanState(null),
  route = "discover",
  results = [],
  radioStatus = "idle",
  radioError = "",
  query = "",
  tag = "",
  libraryQuery = "",
  logo = {},
  sleepDeadline = 0,
  sleepTimer = null,
  loadToken = 0,
  saveTimer,
  toastTimer,
  searchToken = 0,
  modalResolve = null;
const nav = [
  ["discover", "compass", "Home"],
  ["search", "search", "Search"],
  ["downloads", "download", "Downloads"],
  ["stats", "clock", "Listening history"],
  ["radio", "radio", "Live radio"],
  ["library", "library", "Your library"],
  ["liked", "heart", "Liked songs"],
  ["history", "clock", "Recently played"],
  ["settings", "settings", "Settings"],
];
function notify(message) {
  $("toast").textContent = message;
  $("toast").hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => ($("toast").hidden = true), 6000);
}
function persist() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(
    () => window.killa.save(state).catch((e) => notify(e.message)),
    150,
  );
}
function rememberTrack(track) {
  if (!state.tracks.some((t) => t.id === track.id)) state.tracks.push(track);
}
function applyTheme() {
  const dark =
    state.settings.theme === "system"
      ? matchMedia("(prefers-color-scheme: dark)").matches
      : state.settings.theme === "dark";
  document.documentElement.dataset.theme = dark ? "dark" : "light";
  document
    .querySelectorAll(".bird")
    .forEach((img) => (img.src = dark ? logo.white : logo.blue));
}
function go(target) {
  route = target;
  if(target === "lyrics") Features.getLyrics(queue.current);
  if(target === "downloads") Features.refreshDownloads();
  window.location.hash = target;
  render();
  $("content").focus({ preventScroll: true });
}
function renderNav() {
  $("navigation").innerHTML = nav
    .map(
      ([id, i, label]) =>
        `<button class="nav-link ${route === id ? "selected" : ""}" data-route="${id}" ${route === id ? 'aria-current="page"' : ""}>${icon(i)}<span>${label}</span></button>`,
    )
    .join("");
  $("mobile-nav").innerHTML = nav
    .filter(([id]) =>
      ["discover", "search", "library", "downloads", "settings"].includes(id),
    )
    .map(
      ([id, i, label]) =>
        `<button class="nav-link ${route === id ? "selected" : ""}" data-route="${id}" ${route === id ? 'aria-current="page"' : ""}>${icon(i)}<span>${id === "library" ? "Library" : id === "liked" ? "Liked" : label}</span></button>`,
    )
    .join("");
  $("sidebar-playlists").innerHTML =
    state.playlists
      .map(
        (p) =>
          `<button class="playlist-nav" data-route="playlist/${escape(p.id)}">${icon("music")}<span>${escape(p.name)}</span></button>`,
      )
      .join("") || '<p class="legal">Create a collection of your own.</p>';
  $("breadcrumb").textContent =
    route === "discover"
      ? "KillaMusic"
      : route.startsWith("playlist/")
        ? "Playlist"
        : nav.find(([id]) => id === route)?.[2] || "Now playing";
}
function heading(title, subtitle, action = "") {
  return `<div class="page-heading"><div><div class="eyebrow">KillaMusic</div><h1>${escape(title)}</h1><p>${escape(subtitle)}</p></div>${action}</div>`;
}
function empty(title, body, i = "music", button = "") {
  return `<div class="empty"><span class="empty-icon">${icon(i)}</span><h3>${escape(title)}</h3><p>${escape(body)}</p>${button}</div>`;
}
function trackList(tracks, context = "list") {
  if (!tracks.length)
    return empty(
      "There’s room for your next favorite",
      "Add your own audio files, or save a station from Live radio.",
      "music",
      `<button class="primary" data-action="import">${icon("plus")} Add music</button>`,
    );
  return `<div class="track-list"><div class="track-header"><span>#</span><span>Title / artist</span><span>Source</span></div>${tracks.map((t, i) => `<div class="track-row ${queue.current?.id === t.id ? "current" : ""}" data-track="${escape(t.id)}" data-context="${context}"><button class="row-play" data-action="play-track" data-index="${i}" aria-label="Play ${escape(t.title)}">${queue.current?.id === t.id && !audio.paused ? icon("pause") : String(i + 1).padStart(2, "0")}</button><div class="track-art">${t.artwork ? `<img src="${escape(t.artwork)}" alt="" loading="lazy">` : t.source === "radio" ? icon("radio") : icon("music")}</div><div class="track-meta" data-action="play-track" data-index="${i}" role="button" tabindex="0"><strong>${escape(t.title)}</strong><small>${escape(t.author || "Unknown artist")}</small></div><span class="track-type">${t.source === "radio" ? "LIVE" : t.duration ? time(t.duration) : escape(t.format || "AUDIO")}</span><button class="icon-button like-row ${state.liked.includes(t.id) ? "active" : ""}" data-action="like" aria-label="${state.liked.includes(t.id) ? "Unlike" : "Like"} ${escape(t.title)}" aria-pressed="${state.liked.includes(t.id)}">${icon("heart")}</button><button class="icon-button" data-action="track-menu" aria-label="Options for ${escape(t.title)}">${icon("more")}</button></div>`).join("")}</div>`;
}
function getTracks() {
  if (route === "search") return Features.results;
  if (route === "downloads") return Features.downloadTracks;
  if (route === "radio") return results;
  if (route === "liked")
    return state.liked
      .map((id) => state.tracks.find((t) => t.id === id))
      .filter(Boolean);
  if (route === "history" || route === "discover")
    return state.history
      .map((id) => state.tracks.find((t) => t.id === id))
      .filter(Boolean)
      .slice(0, route === "discover" ? 5 : 60);
  if (route.startsWith("playlist/"))
    return (
      state.playlists.find((p) => p.id === route.split("/")[1])?.tracks || []
    )
      .map((id) => state.tracks.find((t) => t.id === id))
      .filter(Boolean);
  return state.tracks.filter((t) =>
    `${t.title} ${t.author}`.toLowerCase().includes(libraryQuery.toLowerCase()),
  );
}
function render() {
  renderNav();
  let html = "";
  if (route === "discover") {
    html = Features.home();
  } else if (route === "search") html = Features.musicPage();
  else if (route === "downloads") html = Features.downloadsPage();
  else if (route === "stats") html = Features.statsPage();
  else if (route === "lyrics") html = Features.lyricsPage();
  else if (route === "radio") {
    html =
      heading(
        "Live radio",
        "Find a station by name or genre",
      ) +
      `<form id="radio-form" class="search-row"><label class="search-field">${icon("search")}<input id="radio-query" aria-label="Search radio stations" placeholder="Search a station, a city, a sound…" value="${escape(query)}" maxlength="200"></label><button class="primary" type="submit">Search</button></form>
  <div class="chips">${[
    ["", "Popular"],
    ["jazz", "Jazz"],
    ["chill", "Chill"],
    ["classical", "Classical"],
    ["rock", "Rock"],
    ["electronic", "Electronic"],
    ["ambient", "Ambient"],
    ["pop", "Pop"],
  ]
    .map(
      ([v, label]) =>
        `<button class="chip ${tag === v ? "active" : ""}" data-tag="${v}">${label}</button>`,
    )
    .join("")}</div>`;
    if (radioStatus === "loading")
      html +=
        '<div class="loading"><div class="spinner"></div>Finding your frequency…</div>';
    else if (radioStatus === "error")
      html += `<div class="error"><h3>We couldn’t reach the directory</h3><p>${escape(radioError)}</p><button class="secondary" data-action="radio-retry">Try again</button></div>`;
    else if (results.length) html += trackList(results, "radio");
    else
      html += empty(
        "No stations found",
        "Try another name or genre. Station availability changes over time.",
        "radio",
      );
    html += `<p class="source-note">${icon("info")} Directory by Radio Browser. Live streams need internet; some stations may be unavailable.</p>`;
  } else if (route === "settings") html = settingsPage();
  else if (route === "player") {
    const t = queue.current;
    html = t
      ? `<div class="page-heading"><h2>Now playing</h2><button class="secondary" data-action="queue">${icon("queue")} Queue</button></div><div class="now-playing-layout"><div class="big-art"><img src="${escape(t.artwork || logo.white || "")}" alt="${t.artwork ? "Cover artwork" : "KillaMusic bird"}"></div><div class="eyebrow">${t.source === "radio" ? "Live radio" : t.source === "local" ? "FROM Playlist" : "Audio stream"}</div><h1>${escape(t.title)}</h1><p>${escape(t.author)}</p><div class="actions-row"><button class="primary" data-action="toggle">${icon(audio.paused ? "play" : "pause")} ${audio.paused ? "Play" : "Pause"}</button><button class="secondary" data-action="like-current">${icon("heart")} ${state.liked.includes(t.id) ? "Liked" : "Like"}</button><button class="secondary" data-route="lyrics">Lyrics</button><button class="secondary" data-action="current-menu">${icon("more")} Options</button></div><p class="source-note">${icon("info")} ${t.source === "local" ? "Local files play without an internet connection." : "Online audio depends on the provider’s availability."}</p></div>`
      : empty(
          "Your next track is waiting",
          "Play something from your library or choose a live station.",
          "music",
        );
  } else {
    const playlist = route.startsWith("playlist/")
      ? state.playlists.find((p) => p.id === route.split("/")[1])
      : null;
    if (route.startsWith("playlist/") && !playlist) {
      go("library");
      return;
    }
    const title =
      playlist?.name ||
      {
        library: "Library",
        liked: "Liked songs",
        history: "Recently played",
      }[route] ||
      "Library";
    const tracks = getTracks();
    html = heading(
      title,
      playlist
        ? `${tracks.length} tracks · Your personal selection`
        : {
            library: `${state.tracks.length} tracks and stations · Stored on this device`,
            liked: `${state.liked.length} favorites · A collection that feels like you`,
            history: "Your last 60 plays, close at hand.",
          }[route] || "",
      route === "library"
        ? '<button class="secondary" data-action="new-playlist">' +
            icon("plus") +
            " New playlist</button>"
        : "",
    );
    html +=
      '<div class="actions-row">' +
      (tracks.length
        ? `<button class="primary" data-action="play-all">${icon("play")} Play all</button><button class="secondary" data-action="shuffle-all">${icon("shuffle")} Shuffle</button>`
        : "");
    if (route === "library")
      html +=
        '<button class="secondary" data-action="import">' +
        icon("plus") +
        ' Add audio files</button><button class="secondary" data-action="add-stream">' +
        icon("radio") +
        " Add stream URL</button>";
    if (playlist)
      html +=
        '<button class="secondary" data-action="rename-playlist">Rename</button><button class="secondary" data-action="delete-playlist">Delete playlist</button>';
    if (route === "history" && tracks.length)
      html +=
        '<button class="secondary" data-action="clear-history">Clear history</button>';
    html += "</div>";
    if (route === "library") {
      html += `<form id="library-form" class="search-row"><label class="search-field">${icon("search")}<input id="library-query" aria-label="Search your library" placeholder="Search your collection…" value="${escape(libraryQuery)}"></label></form>`;
      if (state.playlists.length)
        html +=
          '<div class="cards">' +
          state.playlists
            .map(
              (p) =>
                `<button class="collection-card" data-route="playlist/${escape(p.id)}"><span class="collection-icon">${icon("music")}</span><h3>${escape(p.name)}</h3><small>${p.tracks.length} tracks</small></button>`,
            )
            .join("") +
          "</div>";
    }
    html += trackList(tracks);
  }
  $("content").innerHTML = html;
  applyTheme();
  renderPlayer();
  if (!$("queue-panel").hidden) renderQueue();
}
function settingsPage() {
  const core = (
    heading("Settings", "Playback, sound and local data") +
    `<div class="settings-grid"><section class="settings-card"><h3>Look & feel</h3><div class="setting-row"><label for="theme">Appearance<small>Blue skies, late nights, or follow your system.</small></label><select id="theme">${[
      ["dark", "Dark"],
      ["light", "Light"],
      ["system", "Follow system"],
    ]
      .map(
        ([v, l]) =>
          `<option value="${v}" ${state.settings.theme === v ? "selected" : ""}>${l}</option>`,
      )
      .join("")}</select></div></section>
 <section class="settings-card"><h3>Playback</h3><div class="setting-row"><label for="speed">Playback speed<small>Applied to local files and direct streams.</small></label><select id="speed">${[0.5, 0.75, 1, 1.25, 1.5, 2].map((v) => `<option value="${v}" ${state.settings.speed === v ? "selected" : ""}>${v}×</option>`).join("")}</select></div><div class="setting-row"><label for="sleep">Sleep timer<small>${sleepDeadline ? "Stops at " + new Date(sleepDeadline).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }) : "Let the music wind down with you."}</small></label><select id="sleep">${[
   [0, "Off"],
   [15, "15 minutes"],
   [30, "30 minutes"],
   [60, "60 minutes"],
   [90, "90 minutes"],
 ]
   .map(([v, l]) => `<option value="${v}">${l}</option>`)
   .join("")}</select></div></section>
 <section class="settings-card"><h3>Your data, close to home</h3><p>Libraries, likes, and preferences stay on this computer. Back up your collections to a JSON file. Audio files are referenced in place and aren’t included in backups.</p><div class="actions-row"><button class="secondary" data-action="export">${icon("download")} Export backup</button><button class="secondary" data-action="restore">Restore backup</button></div></section>
 <section class="settings-card"><h3>A few handy shortcuts</h3><p><span class="key">Space</span> Play / pause<br><span class="key">Ctrl + O</span> Add audio files<br><span class="key">Ctrl + → / ←</span> Next / previous track<br><span class="key">Q</span> Open the queue</p></section>
 <section class="settings-card wide"><h3>KillaMusic 1.2.0</h3><p>A home for your local music, YouTube search, and independent radio. Desktop supports local MP3, FLAC, WAV, AAC/M4A, Ogg, Opus and WebM where Chromium’s codecs support them. Both desktop and Android use InnerTubeX through platform-appropriate playback engines. Search and streaming require internet access and depend on YouTube availability; no developer API key is required. Desktop lyrics come from LRCLIB; radio comes from Radio Browser and individual broadcasters. Collections stay on this device.</p><p class="legal">GPL-3.0-only · Design references: ArchiveTune (Rukamori), Vivi Music (vivizzz007), and Metrolist (MetrolistGroup), all GPL-3.0. No code or branding was copied. Electron: MIT; Open Sans: Apache-2.0. Full notices accompany the application. The bird mark was supplied by the project owner.</p></section></div>`
  );
  return core.replace('<div class="settings-grid">','<div class="settings-grid">'+Features.audioSettings()+Features.collectionSettings());
}
async function searchRadio() {
  const token = ++searchToken;
  radioStatus = "loading";
  if (route === "radio") render();
  try {
    const list = await window.killa.radioSearch({
      query,
      tag,
      popular: !query && !tag,
    });
    if (token !== searchToken) return;
    results = list;
    radioStatus = "ready";
  } catch (e) {
    if (token !== searchToken) return;
    radioError = e.message;
    radioStatus = "error";
  }
  if (route === "radio") render();
}
async function importAudio() {
  try {
    const tracks = await window.killa.importAudio();
    tracks.forEach(rememberTrack);
    if (tracks.length) {
      persist();
      notify(
        `${tracks.length} audio ${tracks.length === 1 ? "file" : "files"} added to your library`,
      );
      go("library");
    }
  } catch (e) {
    notify(e.message);
  }
}
function toggleLike(track) {
  if (!track) return;
  rememberTrack(track);
  state.liked = state.liked.includes(track.id)
    ? state.liked.filter((id) => id !== track.id)
    : [track.id, ...state.liked];
  persist();
  render();
}
async function startTrack(track, tracks = [track], index = 0) {
  queue.set(tracks, index);
  await loadCurrent();
}
async function loadCurrent() {
  const track = queue.current;
  if (!track) {
    audio.pause();
    audio.removeAttribute("src");
    audio.load();
    renderPlayer();
    return;
  }
  const token = ++loadToken;
  rememberTrack(track);
  audio.pause();
  if (track.source === "youtube") {
    try {
      const resolved = await window.killa.musicResolve({id:track.id, quality:state.settings.quality});
      if(token !== loadToken) return;
      audio.src = resolved.url;
    } catch(error) { notify(error.message); renderPlayer(); return; }
  } else audio.src = track.url;
  audio.playbackRate = state.settings.speed;
  audio.load();
  renderPlayer();
  if (!$("queue-panel").hidden) renderQueue();
  try {
    await audio.play();
    if (token !== loadToken) return;
    Features.statsPlay(track);
    state.history = [
      track.id,
      ...state.history.filter((id) => id !== track.id),
    ].slice(0, 60);
    persist();
    if ("mediaSession" in navigator) {
      navigator.mediaSession.metadata = new MediaMetadata({
        title: track.title,
        artist: track.author,
        album: track.source === "radio" ? "Live radio" : "KillaMusic",
      });
    }
    render();
  } catch (e) {
    if (token === loadToken && e.name !== "AbortError")
      notify(
        track.source === "local"
          ? "This audio file is unavailable or its format is unsupported. Import it again if it moved."
          : "This station or stream could not be played. Try another station.",
      );
  }
}
async function toggle() {
  if (!queue.current) return;
  if (audio.paused) {
    try {
      await audio.play();
    } catch {
      notify("Could not resume this audio. Select the track to retry.");
    }
  } else audio.pause();
}
function advance(direction, ended = false) {
  if (direction < 0 && audio.currentTime > 3) {
    audio.currentTime = 0;
    return;
  }
  if (queue.advance(direction, ended)) loadCurrent();
  else if (ended) {
    audio.pause();
    renderPlayer();
  }
}
function renderPlayer() {
  const t = queue.current;
  $("now-title").textContent = t?.title || "Nothing playing";
  $("now-author").textContent =
    t?.author || "Search for music or add audio files";
  $("now-artwork").src = t?.artwork || (document.documentElement.dataset.theme === "dark" ? logo.white : logo.blue) || "";
  $("play").innerHTML = icon(audio.paused ? "play" : "pause");
  $("play").disabled = !t;
  $("play").ariaLabel = audio.paused ? "Play" : "Pause";
  $("like-current").innerHTML = icon("heart");
  $("like-current").disabled = !t;
  $("like-current").classList.toggle(
    "active",
    !!t && state.liked.includes(t.id),
  );
  $("like-current").setAttribute(
    "aria-pressed",
    String(!!t && state.liked.includes(t.id)),
  );
  $("shuffle").innerHTML = icon("shuffle");
  $("shuffle").setAttribute("aria-pressed", String(queue.shuffle));
  $("repeat").innerHTML =
    queue.repeat === "one" ? "<span>1</span>" : icon("repeat");
  $("repeat").classList.toggle("active", queue.repeat !== "off");
  $("repeat").ariaLabel = "Repeat: " + queue.repeat;
  $("previous").innerHTML = icon("previous");
  $("next").innerHTML = icon("next");
  $("previous").disabled = !t;
  $("next").disabled = !t;
  $("queue-toggle").innerHTML = icon("queue");
  $("mute").innerHTML = icon(audio.muted ? "mute" : "volume");
  $("volume").value = state.settings.volume;
  $("volume-label").textContent = Math.round(state.settings.volume * 100) + "%";
  updateTime();
}
function updateTime() {
  const live =
    queue.current?.source === "radio" || !Number.isFinite(audio.duration);
  $("elapsed").textContent = time(audio.currentTime);
  $("duration").textContent =
    queue.current && live ? "LIVE" : time(audio.duration);
  $("seek").disabled = !queue.current || live || !audio.duration;
  $("seek").value =
    audio.duration && Number.isFinite(audio.duration)
      ? (audio.currentTime / audio.duration) * 100
      : 0;
}
function toggleQueue() {
  const opening = $("queue-panel").hidden;
  $("queue-panel").hidden = !opening;
  $("queue-toggle").setAttribute("aria-expanded", String(opening));
  if (opening) renderQueue();
}
function renderQueue() {
  $("queue-panel").innerHTML =
    `<div class="queue-head"><h2>Your queue</h2><button class="icon-button" data-action="queue" aria-label="Close queue">${icon("close")}</button></div><p class="section-subtitle">${queue.entries.length} tracks · ${queue.shuffle ? "Shuffle on" : "In your order"}</p><div class="section-head"><h3>Up next</h3><button class="text-button" data-action="clear-upcoming">Clear upcoming</button></div>` +
    (queue.entries.length
      ? queue.entries
          .map(
            (e, i) =>
              `<div class="queue-item ${i === queue.index ? "current" : ""}" data-qindex="${i}"><div class="queue-item-title"><button data-action="queue-play"><strong>${i === queue.index ? "▶ " : ""}${escape(e.track.title)}</strong><small>${escape(e.track.author)}</small></button><button class="icon-button" data-action="queue-remove" aria-label="Remove ${escape(e.track.title)} from queue">${icon("close")}</button></div><div class="queue-item-actions"><button class="icon-button" data-action="queue-up" aria-label="Move up" ${i === 0 ? "disabled" : ""}>${icon("up")}</button><button class="icon-button" data-action="queue-down" aria-label="Move down" ${i === queue.entries.length - 1 ? "disabled" : ""}>${icon("down")}</button></div></div>`,
          )
          .join("")
      : empty(
          "A fresh start",
          "Play a track or add one from its options menu.",
          "queue",
        ));
}
function openModal(body, submit = "Save") {
  if (modalResolve) modalResolve(null);
  $("modal-body").innerHTML = body;
  $("modal-submit").textContent = submit;
  $("modal-submit").hidden = !submit;
  $("modal-cancel").textContent = submit ? "Cancel" : "Close";
  $("modal").showModal();
  setTimeout(() => $("modal").querySelector("input,select")?.focus(), 0);
  return new Promise((resolve) => (modalResolve = resolve));
}
function closeModal(value = null) {
  $("modal").close();
  if (modalResolve) {
    modalResolve(value);
    modalResolve = null;
  }
}
async function playlistDialog(existing) {
  const value = await openModal(
    `<h2>${existing ? "Rename playlist" : "A new listening space"}</h2><p>Give your collection a name that feels right.</p><label for="playlist-name">Playlist name</label><input id="playlist-name" name="name" type="text" required maxlength="100" value="${escape(existing?.name || "")}">`,
  );
  if (!value) return null;
  const name = value.name.trim();
  if (!name) return null;
  if (
    state.playlists.some(
      (p) =>
        p.id !== existing?.id && p.name.toLowerCase() === name.toLowerCase(),
    )
  ) {
    notify("A playlist with that name already exists");
    return null;
  }
  const p = existing || { id: crypto.randomUUID(), tracks: [] };
  p.name = name;
  if (!existing) state.playlists.push(p);
  persist();
  render();
  return p;
}
async function addToPlaylist(track) {
  if (!state.playlists.length) {
    const p = await playlistDialog();
    if (p) {
      p.tracks.push(track.id);
      rememberTrack(track);
      persist();
      render();
      notify("Added to " + p.name);
    }
    return;
  }
  const result = await openModal(
    `<h2>Add to a playlist</h2><p>${escape(track.title)}</p><label for="playlist-choice">Playlist</label><select id="playlist-choice" name="playlist">${state.playlists.map((p) => `<option value="${escape(p.id)}">${escape(p.name)}</option>`).join("")}</select>`,
    "Add track",
  );
  if (result) {
    const p = state.playlists.find((p) => p.id === result.playlist);
    if (p && !p.tracks.includes(track.id)) {
      rememberTrack(track);
      p.tracks.push(track.id);
      persist();
      render();
      notify("Added to " + p.name);
    } else notify("This track is already in the playlist");
  }
}
async function trackMenu(track) {
  if (!track) return;
  const inPlaylist = route.startsWith("playlist/");
  await openModal(
    `<h2>Track options</h2><p>${escape(track.title)}</p>${[...(track.source === "youtube" ? [["download-track", "download", "Download audio"], ...(Features.hasDownload(track.id) ? [["delete-download", "trash", "Delete downloaded audio"]] : []), ["track-radio", "radio", "More from this artist"]] : []), ["play-next", "next", "Play next"], ["enqueue", "queue", "Add to queue"], ["add-playlist", "plus", "Add to playlist"], ["save-track", "library", "Save to library"], ...(inPlaylist ? [["remove-playlist", "trash", "Remove from this playlist"]] : []), ...(state.tracks.some((t) => t.id === track.id) ? [["remove-library", "trash", "Remove from library"]] : [])].map(([action, i, text]) => `<button type="button" class="dialog-option" data-menu="${action}" data-id="${escape(track.id)}">${icon(i)}${text}</button>`).join("")}`,
    "",
  );
}
async function addStream() {
  const value = await openModal(
    '<h2>Your own frequency</h2><p>Add a direct audio URL from a broadcaster or a source you trust. Webpages, YouTube links, and playlist files are not direct audio streams.</p><label for="stream-name">Name</label><input id="stream-name" name="title" type="text" required maxlength="120"><label for="stream-url">HTTP(S) audio URL</label><input id="stream-url" name="url" type="url" required placeholder="https://…">',
    "Add stream",
  );
  if (!value) return;
  try {
    const url = new URL(value.url);
    if (
      !["http:", "https:"].includes(url.protocol) ||
      url.username ||
      url.password
    )
      throw new Error();
    state.tracks.push({
      id: "stream-" + crypto.randomUUID(),
      title: value.title.trim() || "Audio stream",
      author: url.hostname,
      url: url.href,
      source: "stream",
      duration: 0,
    });
    persist();
    go("library");
  } catch {
    notify(
      "Enter a direct HTTP or HTTPS audio URL without a username or password.",
    );
  }
}
async function act(action, element) {
  const row = element.closest("[data-track]"),
    id = row?.dataset.track,
    t =
      state.tracks.find((t) => t.id === id) || results.find((t) => t.id === id) || Features.results.find((t) => t.id === id),
    qindex = Number(element.closest("[data-qindex]")?.dataset.qindex),
    playlist = state.playlists.find((p) => p.id === route.split("/")[1]);
  switch (action) {
    case "import":
      return importAudio();
    case "new-playlist":
      return playlistDialog();
    case "add-stream":
      return addStream();
    case "rename-playlist":
      return playlistDialog(playlist);
    case "delete-playlist": {
      const answer = await openModal(
        `<h2>Delete this playlist?</h2><p>“${escape(playlist.name)}” will be removed. Its tracks stay in your library.</p>`,
        "Delete playlist",
      );
      if (answer) {
        state.playlists = state.playlists.filter((p) => p !== playlist);
        persist();
        go("library");
      }
      return;
    }
    case "clear-history":
      state.history = [];
      persist();
      render();
      return;
    case "play-track": {
      const tracks = getTracks(),
        index = Number(element.dataset.index);
      return startTrack(tracks[index], tracks, index);
    }
    case "play-all": {
      const tracks = getTracks();
      return startTrack(tracks[0], tracks, 0);
    }
    case "shuffle-all": {
      const tracks = getTracks();
      queue.shuffle = true;
      queue.set(tracks, 0);
      return loadCurrent();
    }
    case "like":
      return toggleLike(t);
    case "like-current":
      return toggleLike(queue.current);
    case "track-menu":
      return trackMenu(t);
    case "current-menu":
      return trackMenu(queue.current);
    case "radio-retry":
      return searchRadio();
    case "toggle":
      return toggle();
    case "queue":
      return toggleQueue();
    case "queue-play":
      queue.index = qindex;
      return loadCurrent();
    case "queue-remove":
      if (queue.remove(qindex)) loadCurrent();
      renderQueue();
      return;
    case "queue-up":
      queue.move(qindex, qindex - 1);
      renderQueue();
      return;
    case "queue-down":
      queue.move(qindex, qindex + 1);
      renderQueue();
      return;
    case "clear-upcoming":
      queue.clearUpcoming();
      renderQueue();
      return;
    case "export":
      try {
        if (await window.killa.exportBackup(state))
          notify("Your library backup is saved");
      } catch (e) {
        notify(e.message);
      }
      return;
    case "restore": {
      try {
        const incoming = await window.killa.importBackup();
        if (!incoming) return;
        const answer = await openModal(
          "<h2>Restore this library?</h2><p>This replaces your current collections and preferences. Local audio references only work on the computer where the files were imported. Export your current library first if you want to keep it.</p>",
          "Restore",
        );
        if (answer) {
          state = KillaModel.cleanState(incoming);
          persist();
          audio.volume = state.settings.volume;
          audio.playbackRate = state.settings.speed;
          render();
          notify("Library restored");
        }
      } catch (e) {
        notify(e.message);
      }
      return;
    }
  }
}
document.addEventListener("click", async (event) => {
  const target = event.target.closest(
    "[data-route],[data-action],[data-tag],[data-menu]",
  );
  if (!target) return;
  try {
    if (target.dataset.route) {
      go(target.dataset.route);
      if (target.dataset.route === "radio" && radioStatus === "idle")
        searchRadio();
    } else if (target.dataset.tag !== undefined) {
      tag = target.dataset.tag;
      query = "";
      searchRadio();
    } else if (target.dataset.menu) {
      const t =
        state.tracks.find((t) => t.id === target.dataset.id) ||
        results.find((t) => t.id === target.dataset.id) ||
        Features.results.find((t) => t.id === target.dataset.id) ||
        queue.current;
      const action = target.dataset.menu;
      closeModal();
      if (!t) return;
      if (action === "download-track") {await Features.download(t);}
      else if(action === "delete-download") {await Features.deleteDownload(t.id);}
      else if(action === "track-radio") {await Features.search(t.author + " music");}
      else if (action === "play-next" || action === "enqueue") {
        queue.add(t, action === "play-next");
        rememberTrack(t);
        persist();
        renderPlayer();
        if (!$("queue-panel").hidden) renderQueue();
        notify(action === "play-next" ? "Playing next" : "Added to queue");
      } else if (action === "add-playlist") addToPlaylist(t);
      else if (action === "save-track") {
        rememberTrack(t);
        persist();
        notify("Saved to your library");
        render();
      } else if (action === "remove-playlist") {
        const p = state.playlists.find((p) => p.id === route.split("/")[1]);
        if (p) p.tracks = p.tracks.filter((id) => id !== t.id);
        persist();
        render();
      } else if (action === "remove-library") {
        state.tracks = state.tracks.filter((x) => x.id !== t.id);
        state.liked = state.liked.filter((id) => id !== t.id);
        state.history = state.history.filter((id) => id !== t.id);
        state.playlists.forEach(
          (p) => (p.tracks = p.tracks.filter((id) => id !== t.id)),
        );
        persist();
        render();
        notify("Removed from library. The original audio file is unchanged.");
      }
    } else await act(target.dataset.action, target);
  } catch (e) {
    notify(e.message || "Something went wrong. Please try again.");
  }
});
document.addEventListener("submit", (e) => {
  if (e.target.id === "radio-form") {
    e.preventDefault();
    query = $("radio-query").value.trim();
    tag = "";
    searchRadio();
  } else if (e.target.id === "library-form") {
    e.preventDefault();
    libraryQuery = $("library-query").value;
    render();
  }
});
document.addEventListener("input", (e) => {
  if (e.target.id === "library-query") {
    libraryQuery = e.target.value;
    const pos = e.target.selectionStart;
    render();
    $("library-query").focus();
    $("library-query").setSelectionRange(pos, pos);
  }
});
document.addEventListener("change", (e) => {
  if (e.target.id === "theme") {
    state.settings.theme = e.target.value;
    persist();
    applyTheme();
  }
  if (e.target.id === "speed") {
    state.settings.speed = Number(e.target.value);
    audio.playbackRate = state.settings.speed;
    persist();
  }
  if (e.target.id === "sleep") {
    clearTimeout(sleepTimer);
    const minutes = Number(e.target.value);
    sleepDeadline = minutes ? Date.now() + minutes * 60000 : 0;
    if (minutes)
      sleepTimer = setTimeout(() => {
        audio.pause();
        sleepDeadline = 0;
        notify("Sleep timer finished. Rest well.");
        if (route === "settings") render();
      }, minutes * 60000);
    notify(
      minutes
        ? `Playback will pause in ${minutes} minutes`
        : "Sleep timer turned off",
    );
  }
});
$("modal-form").addEventListener("submit", (event) => {
  event.preventDefault();
  closeModal(Object.fromEntries(new FormData(event.target)));
});
$("modal-cancel").onclick = () => closeModal();
$("modal").addEventListener("cancel", () => closeModal());
$("import-top").onclick = importAudio;
$("new-playlist").onclick = () => playlistDialog();
$("settings-top").onclick = () => go("settings");
$("art-button").onclick = () => go("player");
$("like-current").onclick = () => toggleLike(queue.current);
$("play").onclick = toggle;
$("previous").onclick = () => advance(-1);
$("next").onclick = () => advance(1);
$("shuffle").onclick = () => {
  queue.setShuffle(!queue.shuffle);
  renderPlayer();
  if (!$("queue-panel").hidden) renderQueue();
};
$("repeat").onclick = () => {
  queue.repeat = { off: "all", all: "one", one: "off" }[queue.repeat];
  renderPlayer();
};
$("queue-toggle").onclick = toggleQueue;
$("mute").onclick = () => {
  audio.muted = !audio.muted;
  renderPlayer();
};
$("volume").oninput = (event) => {
  state.settings.volume = Number(event.target.value);
  audio.volume = state.settings.volume;
  audio.muted = false;
  persist();
  $("volume-label").textContent = Math.round(state.settings.volume * 100) + "%";
};
$("seek").oninput = (event) => {
  if (Number.isFinite(audio.duration))
    audio.currentTime = (audio.duration * Number(event.target.value)) / 100;
};
audio.addEventListener("timeupdate", updateTime);
audio.addEventListener("loadedmetadata", () => {
  if (queue.current?.source === "local" && Number.isFinite(audio.duration)) {
    queue.current.duration = audio.duration;
    persist();
  }
  updateTime();
});
["play", "pause", "ended"].forEach((name) =>
  audio.addEventListener(name, () => {
    renderPlayer();
    if (route === "player") render();
  }),
);
audio.addEventListener("ended", () => advance(1, true));
audio.addEventListener("error", () => {
  if (audio.src)
    notify(
      queue.current?.source === "local"
        ? "The file is unavailable or its codec is unsupported."
        : "The live stream is unavailable. Try another station.",
    );
  renderPlayer();
});
document.addEventListener("keydown", (event) => {
  if (event.target.closest("input,select,textarea,dialog")) return;
  if (event.code === "Space") {
    event.preventDefault();
    toggle();
  } else if (event.ctrlKey && event.code === "ArrowRight") {
    event.preventDefault();
    advance(1);
  } else if (event.ctrlKey && event.code === "ArrowLeft") {
    event.preventDefault();
    advance(-1);
  } else if (event.key.toLowerCase() === "q") toggleQueue();
  else if (event.key === "Enter" && event.target.dataset.action)
    act(event.target.dataset.action, event.target);
});
if ("mediaSession" in navigator) {
  for (const [action, fn] of Object.entries({
    play: () => audio.play().catch(() => {}),
    pause: () => audio.pause(),
    nexttrack: () => advance(1),
    previoustrack: () => advance(-1),
    seekto: (details) => {
      if (Number.isFinite(audio.duration)) audio.currentTime = details.seekTime;
    },
  })) {
    try {
      navigator.mediaSession.setActionHandler(action, fn);
    } catch {}
  }
}
window.killa.onMenu((action) => {
  if (action === "import") importAudio();
  else if (action === "toggle") toggle();
  else if (action === "next") advance(1);
  else if (action === "previous") advance(-1);
  else if (action === "settings") go("settings");
});
matchMedia("(prefers-color-scheme: dark)").addEventListener("change", () => {
  if (state.settings.theme === "system") applyTheme();
});
window.addEventListener("hashchange", () => {
  const next = window.location.hash.slice(1) || "discover";
  if (next !== route) {
    route = next;
    render();
    if (route === "radio" && radioStatus === "idle") searchRadio();
  }
});
(async () => {
  try {
    state = KillaModel.cleanState(await window.killa.load());
  } catch (e) {
    notify(e.message);
  }
  try {
    [logo.blue, logo.white] = await Promise.all([
      window.killa.branding("bird-blue.png"),
      window.killa.branding("bird-white.png"),
    ]);
  } catch {}
  audio.volume = state.settings.volume;
  audio.playbackRate = state.settings.speed;
  const hash = location.hash.slice(1);
  route =
    nav.some(([id]) => id === hash) || hash.startsWith("playlist/")
      ? hash
      : "discover";
  render();
  Features.bind();
  if (route === "radio") searchRadio();
})();
