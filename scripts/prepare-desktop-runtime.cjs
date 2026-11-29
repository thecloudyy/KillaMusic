/** Build the shared Kotlin music engine and bundle a platform JRE; no system Java required. */
const {execFileSync}=require('node:child_process');const fs=require('node:fs');const path=require('node:path');
const root=path.resolve(__dirname,'..');const javaHome=process.env.JAVA_HOME;
if(!javaHome)throw new Error('Set JAVA_HOME to JDK 21 or newer');
const win=process.platform==='win32';const gradle=process.env.KILLA_GRADLE || path.join(root,win?'gradlew.bat':'gradlew');
execFileSync(gradle,['--no-daemon',':backend:installDist'],{cwd:root,stdio:'inherit',shell:win});
const target=path.join(root,'desktop/runtime');
if(fs.existsSync(target))throw new Error('desktop/runtime already exists; move it aside before generating a new runtime');
execFileSync(path.join(javaHome,'bin',win?'jlink.exe':'jlink'),['--add-modules','java.base,java.desktop,java.logging,java.naming,java.management,java.net.http,jdk.crypto.ec,jdk.unsupported','--strip-debug','--no-header-files','--no-man-pages','--compress=zip-6','--output',target],{stdio:'inherit'});
console.log('Music engine and private Java runtime prepared:',target);
