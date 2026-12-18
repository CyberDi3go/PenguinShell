#!/usr/bin/env python3
# Terminal Launcher — programas de pantalla completa DENTRO de proot (x86_64, rootfs oficial de
# Debian) con los mismos bytes que manda RawInputView. Requiere un wrapper `run.sh user '<script>'`
# (ver BUILD.md / informe) en $PROOT_RUN. No toca la red salvo lo que haga el programa. Uso:
# PROOT_RUN=/tmp/b28p/run.sh python3 tools/e2e-proot.py
import fcntl, os, pty, select, subprocess, sys, termios, time

RUN = os.environ.get("PROOT_RUN", "/tmp/b28p/run.sh")

def spawn(script):
    m, s = pty.openpty()
    fcntl.ioctl(s, termios.TIOCSWINSZ, b"\x18\x00\x50\x00\x00\x00\x00\x00")
    def pre():
        os.setsid(); fcntl.ioctl(0, termios.TIOCSCTTY, 0)
    p = subprocess.Popen([RUN, "user", script], stdin=s, stdout=s, stderr=s, preexec_fn=pre, close_fds=True)
    os.close(s)
    return p, m

def drain(m, t=0.8):
    out = b""; end = time.time() + t
    while time.time() < end:
        r, _, _ = select.select([m], [], [], 0.1)
        if r:
            try: d = os.read(m, 65536)
            except OSError: break
            if not d: break
            out += d
    return out

def wait_exit(p, t=8):
    end = time.time() + t
    while time.time() < end:
        if p.poll() is not None: return p.returncode
        time.sleep(0.05)
    return None

fails = []
def check(name, ok, extra=""):
    print(("OK   " if ok else "FALLO"), name, extra)
    if not ok: fails.append(name)

H = "export HOME=/tmp/h28; mkdir -p $HOME; cd $HOME; "
def host_file(n):
 # el rootfs está en el árbol del host: /tmp/b28p/rootfs/tmp/h28/<n>
    return os.path.join(os.path.dirname(os.path.abspath(RUN)), "rootfs", "tmp", "h28", n)

for f in ("p1.txt", "p2.txt", "p3.txt"):
    try: os.remove(host_file(f))
    except FileNotFoundError: pass

# nano dentro de proot: escribir, Ctrl+X, y, Intro
p, m = spawn(H + "exec nano --ignorercfiles p1.txt"); drain(m, 2.5)
os.write(m, "hola proot áé".encode()); drain(m, .4); os.write(m, b"\x18"); drain(m, .6); os.write(m, b"y"); drain(m, .4); os.write(m, b"\r")
rc = wait_exit(p); f = host_file("p1.txt")
txt = open(f, encoding="utf-8").read() if os.path.exists(f) else None
check("proot: nano guarda y sale con Ctrl+X", rc == 0 and txt is not None and txt.strip() == "hola proot áé", f"rc={rc} txt={txt!r}"); os.close(m)

# vim dentro de proot
p, m = spawn(H + "exec vim -u NONE -i NONE p2.txt"); drain(m, 2.5)
os.write(m, b"ivim en proot"); drain(m, .4); os.write(m, b"\x1b"); drain(m, .4); os.write(m, b":wq\r")
rc = wait_exit(p); f = host_file("p2.txt")
txt = open(f).read() if os.path.exists(f) else None
check("proot: vim escribe y sale con Esc :wq", rc == 0 and txt is not None and txt.strip() == "vim en proot", f"rc={rc} txt={txt!r}"); os.close(m)

# less y man salen con q; htop y top con q
for name, script in (("less", "exec less /etc/os-release"), ("man", "exec man ls"), ("htop", "exec htop"), ("top", "exec top")):
    p, m = spawn(H + script); out = drain(m, 3.0)
    alive = p.poll() is None
    os.write(m, b"q"); rc = wait_exit(p)
    check(f"proot: {name} arranca y sale con q", alive and rc == 0 and len(out) > 100, f"alive={alive} rc={rc} bytes={len(out)}"); os.close(m)

# Atrás en nano dentro de proot, con bash interactivo (control de trabajos, como en la app):
# ^C no cierra nano; SIGTERM al grupo en primer plano (tcgetpgrp del pty) sí, y la shell sigue viva.
import signal
p, m = spawn(H + "exec bash --norc -i"); drain(m, 2.0)
os.write(m, b"nano --ignorercfiles p3.txt\r"); drain(m, 2.5)
sh_pg = None
os.write(m, b"\x03"); drain(m, .5)
fg = os.tcgetpgrp(m)
check("proot: nano sigue vivo tras ^C", p.poll() is None and fg > 1)
os.killpg(fg, signal.SIGTERM); drain(m, 1.5)
os.write(m, b"echo SALIO-$((40+2))\r"); out = drain(m, 1.5)
check("proot: SIGTERM solo al grupo de nano; la shell sigue viva y responde", p.poll() is None and b"SALIO-42" in out, f"fg={fg}")
os.write(m, b"exit\r"); wait_exit(p); os.close(m)

print("RESULTADO:", "TODO OK" if not fails else f"FALLOS: {fails}")
sys.exit(1 if fails else 0)
