const { spawn } = require('node:child_process');
const readline = require('node:readline');
const path = require('node:path');
const fs = require('node:fs');

class MusicService {
  constructor({ packaged, resourcesPath, root }) {
    this.packaged = packaged; this.resourcesPath = resourcesPath; this.root = root;
    this.child = null; this.pending = new Map(); this.serial = 0;
  }
  start() {
    if (this.child) return;
    const suffix = process.platform === 'win32' ? '.exe' : '';
    const java = this.packaged
      ? path.join(this.resourcesPath, 'music-runtime', 'bin', 'java' + suffix)
      : process.env.KILLA_JAVA || (process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', 'java' + suffix) : path.join(this.root, '.work/toolchains/jdk/bin/java' + suffix));
    const lib = this.packaged ? path.join(this.resourcesPath, 'music-backend/lib') : path.join(this.root, 'backend/build/install/backend/lib');
    if (!fs.existsSync(java) || !fs.existsSync(lib)) throw new Error('Music engine is missing. Run the backend preparation command before packaging.');
    const child = spawn(java, ['-Xmx384m', '-Dfile.encoding=UTF-8', '-cp', path.join(lib, '*'), 'com.killa.backend.MainKt'], { windowsHide: true, stdio: ['pipe', 'pipe', 'pipe'] });
    this.child = child;
    readline.createInterface({ input: child.stdout }).on('line', line => {
      let message; try { message = JSON.parse(line); } catch { return; }
      const task = this.pending.get(message.id); if (!task) return;
      clearTimeout(task.timer); this.pending.delete(message.id);
      if (message.error) task.reject(new Error(message.error)); else task.resolve(message.result);
    });
    // Diagnostic stderr is never relayed to the renderer: upstream failures may include signed URLs.
    child.stderr.on('data', () => {});
    const died = () => { if (this.child === child) this.child = null; for (const p of this.pending.values()) { clearTimeout(p.timer); p.reject(new Error('Music engine stopped. Retry your request.')); } this.pending.clear(); };
    child.on('error', died); child.on('exit', died);
  }
  request(method, params = {}) {
    this.start(); const id = String(++this.serial);
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => { this.pending.delete(id); reject(new Error('Music service timed out. Check your connection and try again.')); }, 90000);
      this.pending.set(id, { resolve, reject, timer });
      this.child.stdin.write(JSON.stringify({ id, method, ...params }) + '\n', error => { if (error) { clearTimeout(timer); this.pending.delete(id); reject(new Error('Music engine is unavailable')); } });
    });
  }
  stop() { this.child?.kill(); this.child = null; }
}
module.exports = { MusicService };
