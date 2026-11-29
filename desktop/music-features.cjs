const { MusicService } = require('./music-service.cjs');
const fs = require('node:fs/promises');
const path = require('node:path');
const { randomUUID } = require('node:crypto');
const { Readable } = require('node:stream');
const { pipeline } = require('node:stream/promises');
const { createWriteStream,createReadStream } = require('node:fs');

function installMusicFeatures({ app, net, protocol, handle, dialog, getWindow }) {
  const service = new MusicService({ packaged: app.isPackaged, resourcesPath: process.resourcesPath, root: path.resolve(__dirname, '..') });
  const streams = new Map(), jobs = new Map();
  const downloadDir = () => path.join(app.getPath('userData'), 'downloads');
  const downloadIndex = () => path.join(downloadDir(), 'index.json');
  let saved = {};
  let writes = Promise.resolve();
  async function index() { try { return JSON.parse(await fs.readFile(downloadIndex(), 'utf8')); } catch (e) { if (e.code === 'ENOENT') return {}; throw new Error('Download index could not be read'); } }
  async function saveIndex() { writes = writes.catch(()=>{}).then(async()=>{await fs.mkdir(downloadDir(),{recursive:true});await fs.writeFile(downloadIndex()+'.tmp',JSON.stringify(saved,null,2));await fs.rename(downloadIndex()+'.tmp',downloadIndex());});return writes; }
  async function resolve(id, quality='high', force=false) {
    if (!/^[A-Za-z0-9_-]{11}$/.test(id)) throw new Error('Invalid music ID');
    const cached = streams.get(id);
    if (!force && cached && Date.now()-cached.at<25*60000 && cached.quality===quality) return cached;
    const value = await service.request('resolve', { videoId: id, quality });
    const url=new URL(value.url);if(url.protocol!=='https:' || !(url.hostname==='googlevideo.com'||url.hostname.endsWith('.googlevideo.com')))throw new Error('Music provider returned an unsupported media host');
    const stream = { ...value, quality, at: Date.now() }; streams.set(id, stream); return stream;
  }
  async function upstream(stream, start, end, signal) {
    const headers = { ...stream.headers, Range: `bytes=${start}-${end}` };
    const r = await net.fetch(stream.url, { headers, signal });
    if (!r.ok) throw new Error(`Audio server returned ${r.status}`);
    return r;
  }
  protocol.handle('killa-stream', async request => {
    const id=new URL(request.url).pathname.slice(1);
    try {
      if(saved[id]) {
        const file=path.join(downloadDir(),saved[id].file);
        try {
          const stat=await fs.stat(file),m=/^bytes=(\d*)-(\d*)$/.exec(request.headers.get('Range')||'');
          const start=m?.[1]?Number(m[1]):m?.[2]?Math.max(0,stat.size-Number(m[2])):0,end=m?.[1]&&m?.[2]?Math.min(stat.size-1,Number(m[2])):stat.size-1;
          if(start>end||start>=stat.size)return new Response(null,{status:416,headers:{'Content-Range':`bytes */${stat.size}`}});
          const headers={'Content-Type':file.endsWith('.webm')?'audio/webm':'audio/mp4','Content-Length':String(end-start+1),'Accept-Ranges':'bytes'};
          if(m)headers['Content-Range']=`bytes ${start}-${end}/${stat.size}`;
          return new Response(request.method==='HEAD'?null:Readable.toWeb(createReadStream(file,{start,end})),{status:m?206:200,headers});
        }catch{}
      }
      let stream=await resolve(id); const total=Number(stream.contentLength);
      const match=/^bytes=(\d*)-(\d*)$/.exec(request.headers.get('Range')||'');
      const start=match?.[1]?Number(match[1]):match?.[2]&&total>0?Math.max(0,total-Number(match[2])):0;
      const end=match?.[2]&&match[1]?Math.min(Number(match[2]),total>0?total-1:Number(match[2])):total>0?total-1:null;
      if(total>0 && start>=total)return new Response(null,{status:416,headers:{'Content-Range':`bytes */${total}`}});
      if(end===null) {const r=await net.fetch(stream.url,{headers:stream.headers});return new Response(r.body,{status:r.status,headers:{'Content-Type':stream.mimeType||'audio/mp4'}});}
      const abort=new AbortController(); request.signal?.addEventListener('abort',()=>abort.abort(),{once:true});
      const chunk=Math.min(2*1024*1024,Math.max(512*1024,Number(stream.chunkSize)||1024*1024));
      async function* data() {
        for(let pos=start;pos<=end;) {
          const stop=Math.min(end,pos+chunk-1);let r;
          try{r=await upstream(stream,pos,stop,abort.signal);}catch(e){if(pos!==start)throw e;stream=await resolve(id,stream.quality,true);r=await upstream(stream,pos,stop,abort.signal);}
          let count=0;for await(const buf of r.body){count+=buf.byteLength;yield buf;}
          if(count!==stop-pos+1)throw new Error('Audio server returned an incomplete range');pos=stop+1;
        }
      }
      const headers={'Content-Type':stream.mimeType||'audio/mp4','Accept-Ranges':'bytes','Content-Length':String(end-start+1)};
      if(match)headers['Content-Range']=`bytes ${start}-${end}/${total}`;
      return new Response(request.method==='HEAD'?null:Readable.toWeb(Readable.from(data())),{status:match?206:200,headers});
    } catch {return new Response('This track is unavailable. Retry or choose another track.',{status:502});}
  });
  handle('music-search', async ({query=''}) => {if(typeof query!=='string'||!query.trim())return [];return service.request('search',{query:query.trim().slice(0,240)});});
  handle('music-playlist',async({playlistId})=>service.request('playlist',{playlistId}));
  handle('music-resolve', async ({id,quality='high'}) => {saved=await index();if(!saved[id])await resolve(id,quality);return {url:`killa-stream://audio/${id}`,downloaded:!!saved[id]};});
  handle('music-downloads', async()=>{saved=await index();return {completed:Object.values(saved),active:[...jobs.values()].map(j=>({id:j.track.id,title:j.track.title,progress:j.progress,state:j.state,error:j.error}))};});
  handle('music-download',async({track,quality='high'})=>{
    if(track?.source!=='youtube'||!/^[A-Za-z0-9_-]{11}$/.test(track.id))throw new Error('Only YouTube tracks can be downloaded here');
    saved=await index();if(saved[track.id])return {started:false,completed:true};if(jobs.get(track.id)?.state==='downloading')return {started:false};jobs.delete(track.id);
    const job={track,progress:0,state:'downloading',abort:new AbortController()};jobs.set(track.id,job);
    (async()=>{let tmp;try {
      const stream=await resolve(track.id,quality);const size=Number(stream.contentLength);if(size<=0)throw new Error('This audio has no finite downloadable length');
      await fs.mkdir(downloadDir(),{recursive:true});const ext=stream.mimeType?.includes('webm')?'.webm':'.m4a';const file=track.id+ext;tmp=path.join(downloadDir(),file+'.part');
      async function* chunks(){for(let pos=0;pos<size;){const end=Math.min(size-1,pos+1024*1024-1);const r=await upstream(stream,pos,end,job.abort.signal);let count=0;for await(const b of r.body){count+=b.byteLength;yield b;}if(count!==end-pos+1)throw new Error('Download was incomplete');pos=end+1;job.progress=pos/size;}}
      await pipeline(Readable.from(chunks()),createWriteStream(tmp),{signal:job.abort.signal});await fs.rename(tmp,path.join(downloadDir(),file));saved[track.id]={track,file,sizeBytes:size,downloadedAt:Date.now()};await saveIndex();jobs.delete(track.id);
    }catch(e){if(tmp)await fs.unlink(tmp).catch(()=>{});if(job.abort.signal.aborted)jobs.delete(track.id);else{job.state='failed';job.error='Download failed. Check your connection and retry.';}}})();return {started:true};
  });
  handle('music-download-cancel',({id})=>{jobs.get(id)?.abort.abort();jobs.delete(id);return true;});
  handle('music-download-delete',async({id})=>{saved=await index();if(saved[id]){await fs.unlink(path.join(downloadDir(),saved[id].file)).catch(()=>{});delete saved[id];await saveIndex();}return true;});
  handle('lyrics',async({title,artist,duration=0})=>{
    if(typeof title!=='string'||typeof artist!=='string')throw new Error('Invalid lyrics query');
    const params=new URLSearchParams({q:`${title} ${artist}`.slice(0,300)});
    const r=await net.fetch('https://lrclib.net/api/search?'+params,{headers:{'User-Agent':'KillaMusic/1.2.0'},signal:AbortSignal.timeout(12000)});if(!r.ok)throw new Error('Lyrics service is unavailable');
    const rows=await r.json();if(!Array.isArray(rows)||!rows.length)return null;
    const clean=s=>s.toLowerCase().replace(/\([^)]*\)|\[[^\]]*\]/g,'').replace(/[^\p{L}\p{N}]+/gu,' ').trim();
    const scored=rows.map(row=>({row,score:(clean(row.trackName)===clean(title)?10:0)+(clean(row.artistName)===clean(artist)?10:0)-(duration?Math.abs(row.duration-duration)/10:0)})).sort((a,b)=>b.score-a.score);
    const row=scored[0].row;return {track:row.trackName,artist:row.artistName,plain:row.plainLyrics||'',synced:row.syncedLyrics||'',instrumental:!!row.instrumental,provider:'LRCLIB'};
  });
  handle('playlist-import-file',async()=>{
    const r=await dialog.showOpenDialog(getWindow(),{title:'Import a playlist',properties:['openFile'],filters:[{name:'Playlist',extensions:['json','m3u','m3u8','csv']}]});if(r.canceled)return null;
    const file=r.filePaths[0],st=await fs.stat(file);if(st.size>10_000_000)throw new Error('Playlist exceeds 10 MB');return {name:path.basename(file,path.extname(file)),extension:path.extname(file).slice(1),content:await fs.readFile(file,'utf8')};
  });
  app.on('before-quit',()=>{service.stop();for(const j of jobs.values())j.abort.abort();});
  return {service};
}
module.exports={installMusicFeatures};
