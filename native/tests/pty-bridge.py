#!/usr/bin/env python3
"""(§24.9, LÓGICA, solo para probar en un PC x86_64): puente entre un proceso JVM y una pty REAL.
Lanza ARGV en una pty (pty.fork: setsid + tty de control, como libtlpty) con el tamaño dado, copia los bytes
de su stdin a la pty y los de la pty a su stdout, sin tocarlos. Sirve de PtyBackend a las pruebas JVM
(el libtlpty.so de producción es JNI/Android y no carga en la JVM de las pruebas).
Uso: pty-bridge.py ROWS COLS CWD SIZEFILE -- ARGV...   (el entorno se hereda tal cual: lo pone el llamante)
Eco: SIZEFILE.echo (1/0). Resize: escribir "rows cols" en SIZEFILE y enviar SIGUSR1 al puente. Sale con el código del hijo (128+señal)."""
import fcntl, os, pty, select, signal, struct, sys, termios
rows, cols, cwd, sizefile = int(sys.argv[1]), int(sys.argv[2]), sys.argv[3], sys.argv[4]
argv = sys.argv[sys.argv.index('--') + 1:]
open(sizefile + '.pid', 'w').write(str(os.getpid()))
pid, fd = pty.fork()
if pid == 0:
    try: os.chdir(cwd)
    except OSError: pass
    fcntl.ioctl(0, termios.TIOCSWINSZ, struct.pack('HHHH', rows, cols, 0, 0))
    os.execvp(argv[0], argv)
fcntl.ioctl(fd, termios.TIOCSWINSZ, struct.pack('HHHH', rows, cols, 0, 0))
def on_usr1(*_):
    try:
        r, c = map(int, open(sizefile).read().split())
        fcntl.ioctl(fd, termios.TIOCSWINSZ, struct.pack('HHHH', r, c, 0, 0))
        os.kill(pid, signal.SIGWINCH)
    except Exception: pass
def on_term(*_):
    try: os.killpg(pid, signal.SIGHUP)
    except Exception: pass
signal.signal(signal.SIGUSR1, on_usr1); signal.signal(signal.SIGTERM, on_term); signal.signal(signal.SIGHUP, on_term)
stdin_open = True
last_echo = None
def publish_echo():
    # Eco del termios de la pty (como NativePty.echoEnabled): 1/0 en SIZEFILE.echo, solo si cambia.
    global last_echo
    try: e = '1' if termios.tcgetattr(fd)[3] & termios.ECHO else '0'
    except Exception: return
    if e != last_echo:
        last_echo = e
        try: open(sizefile + '.echo', 'w').write(e)
        except OSError: pass
while True:
    publish_echo()
    rl = [fd] + ([0] if stdin_open else [])
    try: r, _, _ = select.select(rl, [], [], 0.02)
    except InterruptedError: continue
    if 0 in r:
        d = os.read(0, 65536)
        if not d: stdin_open = False; on_term()
        else:
            while d:
                n = os.write(fd, d); d = d[n:]
    if fd in r:
        try: d = os.read(fd, 65536)
        except OSError: break
        if not d: break
        os.write(1, d)
try: _, st = os.waitpid(pid, 0)
except ChildProcessError: st = 0
try: os.killpg(pid, signal.SIGKILL)
except Exception: pass
sys.exit(os.waitstatus_to_exitcode(st) if os.WIFEXITED(st) else 128 + os.WTERMSIG(st))
