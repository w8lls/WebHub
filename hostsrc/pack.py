from pathlib import Path as P
import shutil,hashlib,tarfile,sys
d=P('staging/windows_amd64')
d.mkdir(exist_ok=True,parents=True)
for path in [*P('sdk/Release').glob('*'),*P('sdk/Resources').glob('*'),P('sdk/LICENSE.txt'),P('sdk/CREDITS.html')]:
 if path.suffix=='.lib' or path.name=='bootstrapc.exe':continue
 dst=d/('webhub.exe' if path.name=='bootstrap.exe' else path.name)
 if path.is_dir():shutil.copytree(path,dst,dirs_exist_ok=True)
 elif not dst.exists() or dst.stat().st_size!=path.stat().st_size:shutil.copyfile(path,dst)
shutil.copytree('main/resources/assets/webhub/html',d/'html',dirs_exist_ok=True)
if not P('obj/webhub.dll').exists():sys.exit(0)
shutil.copyfile('obj/webhub.dll',d/'webhub.dll')
if 'pack' not in sys.argv:sys.exit(0)
def sha(f):
 with open(f,'rb') as r:return hashlib.file_digest(r,'sha256').hexdigest()
archive=P('native/windows_amd64.tar.gz')
with tarfile.open(archive,'w:gz',compresslevel=2) as t:t.add(d,arcname=d.name)
P('main/resources/webhub-cef.sha256').write_text(''.join(f'{sha(f)} {f.relative_to(d).as_posix()}\n' for f in sorted(d.rglob('*')) if f.is_file()),encoding='ascii')
import re
p=P('client/java/com/cinemamod/mcef/MCEFDownloader.java')
p.write_text(re.sub(r'"windows_amd64","[0-9a-f]{64}"','"windows_amd64","'+sha(archive)+'"',p.read_text('utf8')),encoding='utf8')
print(sha(archive))
