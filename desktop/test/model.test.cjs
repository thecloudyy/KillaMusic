const { test } = require("node:test");
const assert = require("node:assert/strict");
const { Queue, cleanState } = require("../src/model.js");
const t = (n) => ({
  id: "stream-" + n,
  title: "Track " + n,
  source: "stream",
  url: "https://example.org/" + n,
});
test("duplicate tracks keep independent queue positions when moved and removed", () => {
  const q = new Queue();
  q.set([t(1), t(1), t(2)], 1);
  const key = q.entries[1].key;
  q.move(1, 2);
  assert.equal(q.entries[q.index].key, key);
  assert.equal(q.remove(0), false);
  assert.equal(q.entries[q.index].key, key);
  assert.equal(q.remove(q.index), true);
  assert.equal(q.current.id, "stream-2");
});
test("repeat rules distinguish an ended track from next button", () => {
  const q = new Queue();
  q.set([t(1), t(2)], 1);
  assert.equal(q.advance(), false);
  q.repeat = "one";
  assert.equal(q.advance(1, true), true);
  assert.equal(q.index, 1);
  assert.equal(q.advance(), false);
  q.repeat = "all";
  assert.equal(q.advance(), true);
  assert.equal(q.index, 0);
  assert.equal(q.advance(-1), true);
  assert.equal(q.index, 1);
});
test("shuffle restores original order including additions without losing the current entry", () => {
  const q = new Queue();
  q.set([t(1), t(2), t(3)], 1);
  const key = q.entries[q.index].key;
  q.setShuffle(true);
  q.add(t(4));
  q.setShuffle(false);
  assert.deepEqual(
    q.entries.map((e) => e.track.id),
    ["stream-1", "stream-2", "stream-3", "stream-4"],
  );
  assert.equal(q.entries[q.index].key, key);
  q.clearUpcoming();
  assert.deepEqual(
    q.entries.map((e) => e.track.id),
    ["stream-1", "stream-2"],
  );
});
test("restoring untrusted backups removes unsafe URLs and dangling library links", () => {
  const s = cleanState({
    tracks: [
      t(1),
      { ...t(2), url: "file:///etc/passwd" },
      { ...t(3), url: "https://user:secret@example.org/audio" },
      { ...t(4), source: "local", url: "killa-media://audio/../../etc/passwd" },
    ],
    liked: ["stream-1", "missing"],
    history: ["missing", "stream-1"],
    playlists: [{ id: "p", name: "Mix", tracks: ["stream-1", "missing"] }],
    settings: { volume: 100, speed: 9, theme: "bad" },
  });
  assert.equal(s.tracks.length, 1);
  assert.deepEqual(s.liked, ["stream-1"]);
  assert.deepEqual(s.playlists[0].tracks, ["stream-1"]);
  assert.equal(s.settings.volume, 1);
  assert.equal(s.settings.speed, 1);
});
