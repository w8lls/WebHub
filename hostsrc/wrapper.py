import re, pathlib,subprocess
root=pathlib.Path('sdk/libcef_dll')
files=[]
for k,body in re.findall(r'set\((LIBCEF_\w+)\s+([^)]*)\)',(root/'CMakeLists.txt').read_text()):
 if k.endswith(('_MAC','_LINUX')): continue
 files.extend(str(root/p) for p in body.split() if p.endswith('.cc') and (root/p).is_file())
assert len(files)>200 and len(set(pathlib.Path(f).stem for f in files))==len(files),len(files)
pathlib.Path('obj/wrap.rsp').write_text(' '.join(files))
