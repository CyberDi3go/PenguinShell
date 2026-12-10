#!/usr/bin/env python3
# Terminal Launcher — prueba de extremo a extremo de la entrada cruda con nano y vim REALES
# en un pty real. Manda exactamente los bytes que mandaría RawInputView (commitText, Ctrl+letra=0x01-0x1A,
# Esc=0x1B, Intro=\r) y comprueba que nano guarda y sale con Ctrl+X, que vim sale con :wq / Esc :q!, y que
# la escalera de «Atrás» (^C → SIGTERM → SIGKILL al grupo en primer plano, vía tcgetpgrp) funciona.
# Solo usa programas del equipo; no toca la red. Uso: python3 tools/e2e-tui.py
import fcntl, os, pty, select, signal, subprocess, sys, tempfile, termios, time

def spawn(argv, cwd):
    m, s = pty.openpty()
    fcntl.ioctl(s, termios.TIOCSWINSZ, b"\x18\x00\x50\x00\x00\x00\x00\x00")  # 24x80
    def pre():
        os.setsid(); fcntl.ioctl(0, termios.TIOCSCTTY, 0)
    env = dict(os.environ, TERM="xterm-256color", LANG="C.UTF-8")
    p = subprocess.Popen(argv, stdin=s, stdout=s, stderr=s, preexec_fn=pre, cwd=cwd, env=env, close_fds=True)
    os.close(s)
    return p, m

def drain(m, t=0.6):
    out = b""; end = time.time() + t
    while time.time() < end:
        r, _, _ = select.select([m], [], [], 0.1)
        if r:
            try: d = os.read(m, 65536)
            except OSError: break
            if not d: break
            out += d
    return out

def wait_exit(p, t=5):
    end = time.time() + t
    while time.time() < end:
        if p.poll() is not None: return p.returncode
        time.sleep(0.05)
    return None

fails = []
def check(name, ok, extra=""):
    print(("OK   " if ok else "FALLO"), name, extra); 
    if not ok: fails.append(name)

d = tempfile.mkdtemp()
# 1) nano: escribir, Ctrl+X, y, nombre, Intro
p, m = spawn(["nano", "--ignorercfiles", "e1.txt"], d)
drain(m, 1.0)
os.write(m, "hola áé€".encode()); drain(m, .3)
os.write(m, b"\x18"); drain(m, .4)          # Ctrl+X
os.write(m, b"y"); drain(m, .3)
os.write(m, b"\r")                          # confirmar nombre
rc = wait_exit(p); drain(m, .2)
txt = open(os.path.join(d, "e1.txt"), encoding="utf-8").read() if os.path.exists(os.path.join(d, "e1.txt")) else None
check("nano guarda y sale con Ctrl+X", rc == 0 and txt is not None and txt.strip() == "hola áé€", f"rc={rc} txt={txt!r}")
os.close(m)

# 2) nano sin cambios: Ctrl+X sale directo
p, m = spawn(["nano", "--ignorercfiles"], d); drain(m, 1.0); os.write(m, b"\x18")
check("nano sin cambios sale con Ctrl+X", wait_exit(p) == 0); os.close(m)

# 3) vim: i texto Esc :wq
p, m = spawn(["vim", "-u", "NONE", "-i", "NONE", "e2.txt"], d); drain(m, 1.0)
os.write(m, b"ihola vim"); drain(m, .3); os.write(m, b"\x1b"); drain(m, .3)
os.write(m, b":wq\r"); rc = wait_exit(p)
f = os.path.join(d, "e2.txt"); txt = open(f).read() if os.path.exists(f) else None
check("vim escribe y sale con Esc :wq", rc == 0 and txt is not None and txt.strip() == "hola vim", f"rc={rc} txt={txt!r}"); os.close(m)

# 4) vim :q! con cambios
p, m = spawn(["vim", "-u", "NONE", "-i", "NONE", "e3.txt"], d); drain(m, 1.0)
os.write(m, b"ix"); drain(m, .3); os.write(m, b"\x1b"); drain(m, .2); os.write(m, b":q\r"); drain(m, .4)
alive = p.poll() is None
os.write(m, b"\x1b:q!\r")
check("vim :q avisa con cambios y Esc :q! sale", alive and wait_exit(p) == 0 and not os.path.exists(os.path.join(d, "e3.txt"))); os.close(m)

# 5) Escalera de «Atrás»: ^C, SIGTERM, SIGKILL al grupo en primer plano (tcgetpgrp del master). Con una
# shell en medio: la shell NO debe morir.
p, m = spawn(["bash", "--norc", "-i"], d); drain(m, .6)
os.write(m, b"trap '' INT TERM; sleep 300\r"); drain(m, .6)   # programa en primer plano que ignora INT y TERM
fg = os.tcgetpgrp(m)
check("el primer plano es un grupo distinto de la shell", fg != p.pid and fg > 1, f"fg={fg} shell={p.pid}")
os.write(m, b"\x03"); drain(m, .4)
try: os.killpg(fg, 0); alive = True
except ProcessLookupError: alive = False
check("^C (SIGINT) lo ignora el programa que lo ignora", alive)
os.killpg(fg, signal.SIGTERM); drain(m, .4)
check("SIGTERM tampoco basta si lo ignora", p.poll() is None)
os.killpg(fg, signal.SIGKILL); drain(m, .6)
check("SIGKILL al grupo en primer plano; la shell sigue viva", p.poll() is None and os.tcgetpgrp(m) == p.pid)
os.write(m, b"exit\r"); wait_exit(p); os.close(m)

# 6) nano y ^C/SIGTERM de «Atrás» (nano ignora ^C; SIGTERM lo cierra)
p, m = spawn(["nano", "--ignorercfiles", "e4.txt"], d); drain(m, 1.0)
os.write(m, b"\x03"); drain(m, .4)
still = p.poll() is None
os.killpg(os.tcgetpgrp(m), signal.SIGTERM)
check("nano: ^C no lo cierra, SIGTERM sí", still and wait_exit(p) is not None); os.close(m)

print("RESULTADO:", "TODO OK" if not fails else f"FALLOS: {fails}")
sys.exit(1 if fails else 0)
