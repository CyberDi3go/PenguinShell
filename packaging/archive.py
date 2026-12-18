"""Normaliza docker export sin extraer archivos del contenedor en el host."""
import hashlib,sys,tarfile,pathlib,os
out=pathlib.Path(sys.argv[1])
seen=set()
total=0
with tarfile.open(fileobj=sys.stdin.buffer,mode='r|*') as src, tarfile.open(out,'w:gz',format=tarfile.GNU_FORMAT,compresslevel=5) as dst:
 for e in src:
  path=pathlib.PurePosixPath(e.name)
  if path.is_absolute() or '..' in path.parts: raise ValueError(e.name)
  if not path.parts: continue
  if str(path) in ('.dockerenv','etc/hosts','etc/hostname','etc/resolv.conf'): continue
  if path.parts[0] in ('dev','sys','proc','run','tmp') and len(path.parts)>1: continue
  if not (e.isreg() or e.issym() or e.isdir() or e.islnk()): continue
  if e.islnk() and e.linkname not in seen: raise ValueError(e.linkname)
  if e.issym() and e.linkname.startswith('/'):
   e.linkname=os.path.relpath(os.path.normpath(e.linkname),'/'+str(path.parent))
  total+=e.size
  if total>7*1024**3 or len(seen)>=499999 or e.size>1024**3: raise ValueError('Imagen demasiado grande')
  seen.add(str(path))
  dst.addfile(e,src.extractfile(e) if e.isreg() else None)
required={'usr/bin/xfwm4','usr/bin/xfdesktop','usr/bin/xfce4-panel','usr/bin/Xtigervnc','usr/bin/xfce4-terminal','usr/bin/sudo','usr/bin/bash','usr/bin/mousepad','usr/bin/thunar','usr/bin/xprop','usr/bin/tigervncpasswd','usr/bin/dbus-run-session','usr/bin/xauth','usr/bin/xdpyinfo','usr/lib/aarch64-linux-gnu/libnss_wrapper.so','usr/local/lib/ps-session.so','usr/local/lib/ps-accept.so','usr/share/penguinshell/packages.tsv'}
if required-seen: raise ValueError(required-seen)
with out.open('rb') as f: pathlib.Path(str(out)+'.sha256').write_text(hashlib.file_digest(f,'sha256').hexdigest()+'\n')
print(len(seen),total,out.stat().st_size)
