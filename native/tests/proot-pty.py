#!/usr/bin/env python3
"""Maneja un bash interactivo bajo proot con un pty (para sudo -i / su / debconf).
Uso: proot-pty.py <wrap|-> <proot> <loader> <rootfs> "<ids>" <home> <user> -- 'esperar=>enviar' ...
Cada paso espera la expresión regular y envía el texto; imprime la transcripción sin secuencias ANSI.
PROOT_HOSTNAME y TERMV (por defecto dumb) se leen del entorno."""
import os, pty, sys, time, select, re
wrap, binp, loader, rootfs, ids, home, user = sys.argv[1:8]
steps = sys.argv[9:]
argv = ([wrap] if wrap != '-' else []) + [binp, '--kill-on-exit', '--link2symlink'] + ids.split() + [
    '-r', rootfs, '-b', '/dev', '-b', '/proc', '-b', '/sys', '-w', home, '/usr/bin/env', '-i', 'HOME=' + home,
    'USER=' + user, 'LOGNAME=' + user, 'TERM=' + os.environ.get('TERMV', 'dumb'), 'LANG=C.UTF-8',
    'PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin', '/bin/bash', '-l']
env = {'PROOT_LOADER': loader, 'PROOT_TMP_DIR': os.environ.get('PROOT_TMP_DIR', '/tmp'), 'PATH': '/usr/bin:/bin'}
if os.environ.get('PROOT_HOSTNAME'): env['PROOT_HOSTNAME'] = os.environ['PROOT_HOSTNAME']
pid, fd = pty.fork()
if pid == 0: os.execve(argv[0], argv, env)
buf = b''; full = b''
def rd(pat, to=60):
    global buf, full
    end = time.time() + to
    while time.time() < end:
        if re.search(pat.encode(), buf): return True
        r, _, _ = select.select([fd], [], [], 0.5)
        if r:
            try: d = os.read(fd, 4096)
            except OSError: return False
            if not d: return False
            buf += d; full += d
    return False
ok = True
for st in steps:
    pat, _, snd = st.partition('=>')
    if not rd(pat): print('!! timeout esperando', repr(pat)); ok = False; break
    buf = b''; time.sleep(0.2); os.write(fd, (snd + '\n').encode())
rd('@@never@@', 2)
try: os.kill(pid, 9)
except OSError: pass
print(re.sub(r'\x1b(\[[0-9;?]*[a-zA-Z]|\][^\x07]*\x07)', '', full.decode('utf-8', 'replace')))
sys.exit(0 if ok else 1)
