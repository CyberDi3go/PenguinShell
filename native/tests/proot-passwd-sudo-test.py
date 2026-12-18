#!/usr/bin/env python3
"""(§24.8, LÓGICA, solo para probar en un PC x86_64): ¿`sudo -i` entra con la contraseña dada?
proot como ProotCommand.build con usuario (-i 1000:1000, env -i), sin bash interactivo: /bin/sh -c 'sudo -k; sudo -i ...'.
sudo exige tty para pedir la contraseña, por eso va en una pty de verdad (la contraseña se escribe como bytes + \\n,
como hace sendSecret). La contraseña llega por la variable TL_PW (no por argv).
Uso: TL_PW=... proot-passwd-sudo-test.py --proot P --loader L --rootfs R [--tmp T] [--user prueba]
Imprime 'RESULT sudo_root=True|False prompts=N' y sale con 0 si sudo -i entró como root (uid 0)."""
import argparse, os, pty, re, select, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tl_bench_common as c
ap = argparse.ArgumentParser()
ap.add_argument('--proot', required=True); ap.add_argument('--loader', required=True); ap.add_argument('--rootfs', required=True)
ap.add_argument('--tmp', default='/tmp/b7/passwd-tmp'); ap.add_argument('--user', default=c.USER)
a = ap.parse_args()
pw = os.environ['TL_PW'].encode('utf-8')
os.makedirs(a.tmp, exist_ok=True)
script = "sudo -k; sudo -i sh -c 'echo ROOTUID=$(id -u)-END'; echo EXIT=$?"
argv = c.proot_argv(a.proot, a.rootfs, ['/bin/sh', '-c', script], user=a.user)
env = c.proot_env(a.loader, a.tmp)
pid, fd = pty.fork()
if pid == 0:
    os.execve(argv[0], argv, env)
buf = b''; prompts = 0; sent = 0; end = time.time() + 90
while time.time() < end:
    r, _, _ = select.select([fd], [], [], 0.2)
    if r:
        try: d = os.read(fd, 65536)
        except OSError: break
        if not d: break
        buf += d
    if len(re.findall(rb'password for', buf)) > sent and sent < 4:
        sent += 1; time.sleep(0.3); os.write(fd, pw + b'\n')
    if re.search(rb'EXIT=\d+', buf): break
prompts = len(re.findall(rb'password for', buf))
try: os.close(fd)
except OSError: pass
try: os.waitpid(pid, 0)
except Exception: pass
txt = re.sub(rb'\x1b(\[[0-9;?]*[a-zA-Z]|\][^\x07]*\x07)', b'', buf).replace(b'\r', b'').decode('utf-8', 'replace')
ok = 'ROOTUID=0-END' in txt
# Nunca se imprime la contraseña: solo lo que dijo sudo, con la contraseña tapada por si el eco la devolviera.
shown = txt.replace(pw.decode('utf-8'), '<pw>')
sys.stdout.write(shown[-1500:] + '\n')
print('RESULT sudo_root=%s prompts=%d' % (ok, prompts))
sys.exit(0 if ok else 1)
