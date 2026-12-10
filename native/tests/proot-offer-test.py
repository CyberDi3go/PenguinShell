#!/usr/bin/env python3
"""Reproduce en x86_64 el camino de la app para la oferta de paquetes (, BUILD, solo lectura de la app):
 proot como ProotCommand.build (usuario: -i 1000:1000, env -i, bash -l), línea de arranque de ShellScripts.init escrita
 nada más arrancar, la orden EXTRAS_COMMAND (sudo sh -c 'apt-get update && apt-get install ...') enviada con la shell libre,
 y la contraseña escrita como bytes + \\n cuando aparece "password for". Termina con ` grok` (127) y ` exit`, y muestra el
 código de salida de proot (waitpid, como TlPty.waitFor).
Uso: proot-offer-test.py --proot P --loader L --rootfs R [--wrap tl-seccomp-exec] [--password PW] [--bad] [--cmd 'orden']
Escribe la transcripción (sin ANSI) en stdout y un resumen 'RESULT ...' al final. Código 0 si sudo aceptó la contraseña."""
import argparse, os, pty, re, select, struct, sys, termios, fcntl, time, secrets
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tl_bench_common as c
ap = argparse.ArgumentParser()
ap.add_argument('--proot', required=True); ap.add_argument('--loader', required=True); ap.add_argument('--rootfs', required=True)
ap.add_argument('--wrap'); ap.add_argument('--password', default='Clave-prueba-123'); ap.add_argument('--bad', action='store_true')
ap.add_argument('--tmp', default='/tmp/b7/offer-tmp'); ap.add_argument('--host', default='pixel-dev')
ap.add_argument('--timeout', type=int, default=600)
ap.add_argument('--cmd', default="sudo sh -c 'DEBIAN_FRONTEND=noninteractive apt-get update -q && DEBIAN_FRONTEND=noninteractive "
                "apt-get install -y -q --no-install-recommends bash-completion procps libterm-readline-gnu-perl'")
a = ap.parse_args()
os.makedirs(a.tmp, exist_ok=True)
nonce = secrets.token_hex(8)
argv = ([a.wrap] if a.wrap else []) + c.proot_argv(a.proot, a.rootfs, ['/bin/bash', '-l'])
env = c.proot_env(a.loader, a.tmp, host=a.host)
pid, fd = pty.fork()
if pid == 0: os.execve(argv[0], argv, env)
fcntl.ioctl(fd, termios.TIOCSWINSZ, struct.pack('HHHH', 24, 80, 0, 0))   # start(cols=80, rows=24)
os.write(fd, c.tl_init_line(nonce, '/home/prueba'))
buf = b''; full = b''
def echo_on():
    return bool(termios.tcgetattr(fd)[3] & termios.ECHO)
def rd(pat, to):
    global buf, full
    end = time.time() + to; rx = re.compile(pat.encode())
    while time.time() < end:
        m = rx.search(buf)
        if m: buf = buf[m.end():]; return m
        r, _, _ = select.select([fd], [], [], 0.2)
        if r:
            try: d = os.read(fd, 65536)
            except OSError: return None
            if not d: return None
            buf += d; full += d
    return None
mark = r'\x1b\]6973;%s;p;(\d+);' % nonce
res = {}
res['first_mark'] = bool(rd(mark, 60))
t0 = time.time()
os.write(fd, (a.cmd + '\n').encode())
res['password_prompt'] = bool(rd(r'password for \w+:', 60))
if res['password_prompt']:
    time.sleep(0.3)
    res['echo_off_at_prompt'] = not echo_on()
    pw = ('mala-' + a.password if a.bad else a.password)
    os.write(fd, (pw + '\n').encode())
    # tras la contraseña: o 'Sorry', o avance de apt; en ambos casos acabamos con una marca de prompt
    m = rd(r'Sorry, try again|Get:1|Hit:1|Ign:1|Reading package lists', 60)
    res['sudo_accepted'] = bool(m) and not m.group(0).startswith(b'Sorry')
    if not res['sudo_accepted'] and a.bad:
        for _ in range(2):
            if rd(r'password for \w+:', 20): time.sleep(0.3); os.write(fd, (('mala2-' + a.password) + '\n').encode())
res['back_at_prompt'] = bool(rd(mark, a.timeout))
res['cmd_status'] = None
os.write(fd, b' echo ST=$?\n'); mm = rd(r'ST=(\d+)', 20)
res['cmd_status'] = int(mm.group(1)) if mm else None
os.write(fd, b'grok-no-existe\n'); rd(r'command not found', 20); rd(mark, 20)
os.write(fd, b' exit\n')
code = None; end = time.time() + 20
while time.time() < end:
    try:
        r, _, _ = select.select([fd], [], [], 0.2)
        if r: os.read(fd, 65536)
    except OSError: pass
    w, st = os.waitpid(pid, os.WNOHANG)
    if w: code = os.waitstatus_to_exitcode(st); break
res['proot_exit_code'] = code
res['secs'] = round(time.time() - t0, 1)
txt = re.sub(r'\x1b(\[[0-9;?]*[a-zA-Z]|\][^\x07]*\x07)', '', full.decode('utf-8', 'replace')).replace('\r', '')
sys.stdout.write(txt[-6000:] + '\n')
print('RESULT ' + ' '.join(f'{k}={v}' for k, v in res.items()))
sys.exit(0 if res.get('sudo_accepted') else 1)
