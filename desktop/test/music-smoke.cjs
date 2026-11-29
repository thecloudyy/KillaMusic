const {_electron:electron,expect}=require('@playwright/test');
const path=require('node:path');const fs=require('node:fs/promises');
(async()=>{
 const dir=path.resolve(__dirname,'../../verification/music-smoke-'+Date.now());await fs.mkdir(dir,{recursive:true});
 const app=await electron.launch({args:[path.resolve(__dirname,'..'),`--user-data-dir=${dir}`]});const page=await app.firstWindow();const errors=[];page.on('pageerror',e=>errors.push(e.message));
 try {
 await page.getByLabel('Search music',{exact:true}).fill('Clair de lune Menahem Pressler');await page.locator('#music-search-form button[type="submit"]').click();
 const row=page.locator('[data-track="-Bxpm0EmOMU"]');await expect(row).toBeVisible({timeout:90000});await expect.poll(()=>row.locator('.track-art img').evaluate(img=>img.naturalWidth),{timeout:15000}).toBeGreaterThan(0);
 await page.screenshot({path:path.resolve(__dirname,'../../verification/music-search-1.2.png')});
 await row.locator('.row-play').click();await expect.poll(()=>page.locator('#audio').evaluate(a=>a.currentTime),{timeout:90000}).toBeGreaterThan(1);
 await page.locator('#play').click();await expect.poll(()=>page.locator('#audio').evaluate(a=>a.paused)).toBe(true);await page.locator('#seek').fill('50');await expect.poll(()=>page.locator('#audio').evaluate(a=>a.currentTime)).toBeGreaterThan(100);
 await row.getByRole('button',{name:/Options for/}).click();await page.getByRole('button',{name:'Download audio',exact:true}).click();
 let downloads;await expect.poll(async()=>{downloads=await page.evaluate(()=>window.killa.musicDownloads());return downloads.completed.length;},{timeout:120000}).toBe(1);
 await app.evaluate(async({session})=>session.defaultSession.enableNetworkEmulation({offline:true}));
 await row.locator('.row-play').click();await expect.poll(()=>page.locator('#audio').evaluate(a=>a.currentTime),{timeout:15000}).toBeGreaterThan(.5);
 await page.locator('#play').click();await app.evaluate(async({session})=>session.defaultSession.disableNetworkEmulation());
 await page.locator('#navigation [data-route="settings"]').click();await page.getByLabel('Equalizer 125 hertz',{exact:true}).fill('4');await page.getByLabel('Volume leveling').check();
 await expect(page.getByLabel('Equalizer 125 hertz',{exact:true})).toHaveValue('4');
 await page.screenshot({path:path.resolve(__dirname,'../../verification/music-settings-1.2.png')});
 await page.setViewportSize({width:390,height:844});await page.locator('#mobile-nav [data-route="search"]').click();await page.screenshot({path:path.resolve(__dirname,'../../verification/music-mobile-1.2.png')});
 if(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth))throw Error('Horizontal overflow');
 const lyric=await page.evaluate(()=>window.killa.lyrics({title:'Yesterday',artist:'The Beatles',duration:125}));if(!lyric?.plain&&!lyric?.synced)throw Error('Real lyric lookup did not return lyrics');
 if(errors.length)throw Error(errors.join('\n'));console.log(JSON.stringify({search:true,streaming:true,seeking:true,downloadBytes:downloads.completed[0].sizeBytes,offlineReplay:true,equalizer:true,lyrics:true,mobile:true,pageErrors:0}));
 }finally{await app.close();}
})().catch(e=>{console.error(e);process.exit(1)});
