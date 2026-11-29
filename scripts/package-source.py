"""Produce an auditable source ZIP; intentionally excludes generated build data."""
from pathlib import Path
import hashlib
import os
import zipfile

root = Path(__file__).resolve().parents[1]
out = root / 'releases/KillaMusic-1.2.0-source.zip'
out.parent.mkdir(exist_ok=True)
excluded = {'.git', '.gradle', '.idea', '.work', 'node_modules', 'build', 'releases', 'runtime', '__pycache__', '.cxx'}
secret_names = {'local.properties', 'signing.properties', 'local-password.txt'}
files = []
for folder, dirs, names in os.walk(root):
    dirs[:] = [d for d in dirs if d not in excluded and 'smoke-' not in d]
    for name in names:
        p = Path(folder) / name
        if name not in secret_names and p.suffix not in ('.jks', '.keystore', '.apk', '.AppImage', '.exe'):
            files.append(p)
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for p in sorted(files):
        z.write(p, Path('KillaMusic') / p.relative_to(root))
with zipfile.ZipFile(out) as z:
    assert z.testzip() is None
    required = ['README.md', 'BUILDING.md', 'LICENSE', 'gradlew', 'gradle/wrapper/gradle-wrapper.jar', 'app/build.gradle.kts', 'desktop/package-lock.json', 'assets/source/bird-original.jpeg', 'licenses/corresponding-source/innertubex-v0.13.1.tar.gz', 'licenses/corresponding-source/quackjs-0.1.4.tar.gz']
    for name in required:
        assert f'KillaMusic/{name}' in z.namelist(), f'Missing {name}'
raw = sum(p.stat().st_size for p in files)
print(f'{out}\n{len(files)} source/evidence files; {raw:,} bytes uncompressed; {out.stat().st_size:,} bytes ZIP')
print('This contains source and verification evidence. Build outputs, SDKs, dependencies, caches and signing keys are excluded.')
print('SHA-256:', hashlib.sha256(out.read_bytes()).hexdigest())
