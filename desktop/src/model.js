(function (root) {
  "use strict";
  function validTrack(t) {
    return (
      t &&
      typeof t.id === "string" &&
      typeof t.title === "string" &&
      typeof t.url === "string" &&
      ((t.source === "local" &&
        /^killa-media:\/\/audio\/local-[a-f0-9]{24}$/.test(t.url)) ||
        (t.source === "youtube" && /^[A-Za-z0-9_-]{11}$/.test(t.id) && t.url === `killa-stream://audio/${t.id}`) ||
        (["radio", "stream"].includes(t.source) &&
          /^https?:\/\//.test(t.url) &&
          !new URL(t.url).username &&
          !new URL(t.url).password))
    );
  }
  function cleanState(data) {
    const tracks = Array.isArray(data?.tracks)
      ? data.tracks.filter((t) => {
          try {
            return validTrack(t);
          } catch {
            return false;
          }
        })
      : [];
    const ids = new Set(tracks.map((t) => t.id));
    return {
      version: 1,
      queueSnapshot: data?.queueSnapshot && Array.isArray(data.queueSnapshot.tracks) ? {tracks:data.queueSnapshot.tracks.filter(t=>{try{return validTrack(t);}catch{return false;}}).slice(0,2000),index:Math.max(0,Number(data.queueSnapshot.index)||0),repeat:['off','all','one'].includes(data.queueSnapshot.repeat)?data.queueSnapshot.repeat:'off'} : null,
      stats: data?.stats && typeof data.stats === 'object' ? Object.fromEntries(Object.entries(data.stats).filter(([key,value])=>/^\d{4}-\d{2}-\d{2}$/.test(key)&&value&&typeof value==='object').map(([key,value])=>[key,{seconds:Math.max(0,Number(value.seconds)||0),plays:Math.max(0,Number(value.plays)||0)}])) : {},
      tracks: [...new Map(tracks.map((t) => [t.id, t])).values()],
      liked: Array.isArray(data?.liked)
        ? [...new Set(data.liked.filter((id) => ids.has(id)))]
        : [],
      history: Array.isArray(data?.history)
        ? data.history.filter((id) => ids.has(id)).slice(0, 60)
        : [],
      playlists: Array.isArray(data?.playlists)
        ? data.playlists
            .filter(
              (p) =>
                typeof p.id === "string" &&
                typeof p.name === "string" &&
                Array.isArray(p.tracks),
            )
            .map((p) => ({
              ...p,
              name: p.name.slice(0, 100),
              tracks: [...new Set(p.tracks.filter((id) => ids.has(id)))],
            }))
        : [],
      settings: {
        quality: ['low','medium','high'].includes(data?.settings?.quality) ? data.settings.quality : 'high',
        equalizer: Array.isArray(data?.settings?.equalizer)&&data.settings.equalizer.length===10 ? data.settings.equalizer.map(v=>Math.max(-12,Math.min(12,Number(v)||0))) : Array(10).fill(0),
        normalization: !!data?.settings?.normalization,
        autoplay: !!data?.settings?.autoplay,
        crossfade: Math.max(0,Math.min(12,Number(data?.settings?.crossfade)||0)),
        theme: ["system", "light", "dark"].includes(data?.settings?.theme)
          ? data.settings.theme
          : "dark",
        volume: Number.isFinite(data?.settings?.volume)
          ? Math.max(0, Math.min(1, data.settings.volume))
          : 0.8,
        speed: [0.5, 0.75, 1, 1.25, 1.5, 2].includes(data?.settings?.speed)
          ? data.settings.speed
          : 1,
      },
    };
  }
  class Queue {
    constructor() {
      this.entries = [];
      this.index = -1;
      this.serial = 0;
      this.repeat = "off";
      this.shuffle = false;
      this.original = [];
    }
    get current() {
      return this.entries[this.index]?.track;
    }
    set(tracks, index = 0) {
      this.entries = tracks.map((track) => ({ key: ++this.serial, track }));
      this.index = tracks.length
        ? Math.max(0, Math.min(index, tracks.length - 1))
        : -1;
      this.original = [...this.entries];
      if (this.shuffle) this.setShuffle(true);
    }
    add(track, next = false) {
      const e = { key: ++this.serial, track };
      this.entries.splice(next ? this.index + 1 : this.entries.length, 0, e);
      this.original.push(e);
      if (this.index < 0) this.index = 0;
    }
    remove(index) {
      if (index < 0 || index >= this.entries.length) return false;
      const current = this.entries[this.index];
      const [item] = this.entries.splice(index, 1);
      this.original = this.original.filter((e) => e.key !== item.key);
      if (item === current)
        this.index = Math.min(index, this.entries.length - 1);
      else this.index = this.entries.indexOf(current);
      return item === current;
    }
    move(from, to) {
      if (
        from < 0 ||
        to < 0 ||
        from >= this.entries.length ||
        to >= this.entries.length
      )
        return;
      const current = this.entries[this.index];
      const [entry] = this.entries.splice(from, 1);
      this.entries.splice(to, 0, entry);
      this.index = this.entries.indexOf(current);
      if (!this.shuffle) this.original = [...this.entries];
    }
    advance(direction = 1, ended = false) {
      if (!this.entries.length) return false;
      if (ended && this.repeat === "one") return true;
      let next = this.index + direction;
      if (next < 0 || next >= this.entries.length) {
        if (this.repeat !== "all") return false;
        next = (next + this.entries.length) % this.entries.length;
      }
      this.index = next;
      return true;
    }
    setShuffle(enabled) {
      const current = this.entries[this.index];
      this.shuffle = enabled;
      if (enabled) {
        const before = this.entries.slice(0, this.index + 1),
          after = this.entries.slice(this.index + 1);
        for (let i = after.length - 1; i > 0; i--) {
          const j = Math.floor(Math.random() * (i + 1));
          [after[i], after[j]] = [after[j], after[i]];
        }
        this.entries = [...before, ...after];
      } else {
        this.entries = this.original.filter((e) =>
          this.entries.some((x) => x.key === e.key),
        );
        this.index = this.entries.indexOf(current);
      }
    }
    clearUpcoming() {
      this.entries = this.entries.slice(0, this.index + 1);
      this.original = this.original.filter((e) => this.entries.includes(e));
    }
  }
  const api = { Queue, cleanState, validTrack };
  if (typeof module !== "undefined") module.exports = api;
  else root.KillaModel = api;
})(typeof window === "undefined" ? globalThis : window);
