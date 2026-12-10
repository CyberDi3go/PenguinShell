#!/usr/bin/env python3
"""Prueba de salida masiva (PLAN §24.2.8,, BUILD): bash de la app bajo proot (x86_64) por una PTY como la de libtlpty (80x24, lectura de 16 KiB
como `LinuxSession`). Casos: `yes | head -100000` (con `2>/dev/null` en `yes`: sin él, `yes: standard output: Broken pipe` añade 35 bytes y 1 línea de stderr, no es pérdida de datos), `seq 1 200000`, una línea de 1 MiB sin salto, `yes` con códigos ANSI, y Ctrl+C a mitad de un `yes` sin fin.
Para cada caso comprueba que no se pierde ningún byte (bytes y líneas recibidos == esperados, con ONLCR: cada \\n llega como \\r\\n), que no se cuelga
y mide tiempo, bytes/s, tamaño de las lecturas y bytes por ventana de 16 ms (lo que le llega al agrupador de la UI). Con --rate limita el consumidor
(bytes/s) para simular un render lento: ahí se comprueba la contrapresión (el productor se bloquea, no se pierde nada).
Ctrl+C: tiempo desde el 0x03 hasta la siguiente marca de prompt (<1 s) y que la shell sigue usable (`echo USABLE-$((6*7))`).
Uso: proot-output-stress.py --proot P --loader L --rootfs R [--rate BYTES_POR_S] [--json out.json] [--runs N]
Código de salida 0 si todo PASS."""
import argparse, json, os, pty, re, select, secrets, statistics as st, struct, sys, termios, fcntl, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tl_bench_common as c
ap = argparse.ArgumentParser()
ap.add_argument('--proot', required=True); ap.add_argument('--loader', required=True); ap.add_argument('--rootfs', required=True)
ap.add_argument('--tmp', default='/tmp/tl-bench/tmp'); ap.add_argument('--rate', type=float, default=0, help='bytes/s del consumidor (0 = sin límite)')
ap.add_argument('--runs', type=int, default=3); ap.add_argument('--json'); ap.add_argument('--cols', type=int, default=80); ap.add_argument('--rows', type=int, default=24)
a = ap.parse_args()
os.makedirs(a.tmp, exist_ok=True)
READ = 16 * 1024
fails = 0
def check(name, ok, detail=''):
    global fails
    print(('PASS  ' if ok else 'FAIL  ') + name + (f'  ({detail})' if detail else ''), flush=True)
    if not ok: fails += 1

class Sess:
    def __init__(self):
        self.nonce = secrets.token_hex(8)
        argv = c.proot_argv(a.proot, a.rootfs, ['/bin/bash', '-l'])
        self.pid, self.fd = pty.fork()
        if self.pid == 0: os.execve(argv[0], argv, c.proot_env(a.loader, a.tmp))
        fcntl.ioctl(self.fd, termios.TIOCSWINSZ, struct.pack('HHHH', a.rows, a.cols, 0, 0))
        os.write(self.fd, c.tl_init_line(self.nonce, '/home/' + c.USER))
        self.mark = re.compile(rb'\x1b\]6973;' + self.nonce.encode() + rb';p;')
        self.buf = bytearray()
        self.reads = []          # (t, n)
        assert self.pump(lambda: self.mark.search(self.buf), 60), 'sin prompt inicial'
        self.buf.clear()
    def pump(self, cond, timeout):
        """Lee de 16 KiB en 16 KiB (limitado a --rate) hasta cond() o timeout. Guarda (t, n) de cada lectura."""
        end = time.perf_counter() + timeout
        while time.perf_counter() < end:
            if cond(): return True
            r, _, _ = select.select([self.fd], [], [], 0.02)
            if r:
                try: d = os.read(self.fd, READ)
                except OSError: return cond()
                if not d: return cond()
                self.reads.append((time.perf_counter(), len(d))); self.buf += d
                if a.rate: time.sleep(len(d) / a.rate)
        return cond()
    def send(self, b): os.write(self.fd, b)
    def close(self):
        try: self.send(b' exit\n')
        except OSError: pass
        time.sleep(0.1)
        try: os.kill(self.pid, 9)
        except OSError: pass
        try: os.waitpid(self.pid, 0)
        except OSError: pass
        os.close(self.fd)

def windows(reads, t0, t1, w=0.016):
    b = {}
    for t, n in reads:
        if t0 <= t <= t1: b[int((t - t0) / w)] = b.get(int((t - t0) / w), 0) + n
    return sorted(b.values())
def pct(xs, p): return xs[min(len(xs) - 1, int(len(xs) * p))] if xs else 0

def run_case(s, name, cmd, exp_bytes, exp_lines, tail=0, timeout=120):
    tag = secrets.token_hex(4)
    B, E = f'BEGIN-{tag}', f'END-{tag}'
    s.buf.clear(); s.reads.clear()
    t0 = time.perf_counter()
    s.send(f" printf '%s\\n' {B}; {cmd}; printf '%s\\n' {E}\n".encode())
    done = s.pump(lambda: (E + '\r\n').encode() in s.buf and s.mark.search(s.buf, s.buf.find((E + '\r\n').encode())), timeout)
    t1 = time.perf_counter()
    check(f'{name}: termina (sin cuelgue)', done, f'{t1 - t0:.2f} s')
    if not done: return None
    data = bytes(s.buf)
    i = data.find((B + '\r\n').encode()); j = data.rfind((E + '\r\n').encode())
    payload = data[i + len(B) + 2:j]
    nl = payload.count(b'\r\n')
    check(f'{name}: bytes recibidos', len(payload) == exp_bytes, f'{len(payload)} de {exp_bytes}')
    check(f'{name}: líneas recibidas', nl == exp_lines, f'{nl} de {exp_lines}')
    secs = t1 - t0
    ws = windows(s.reads, t0, t1)
    sizes = sorted(n for t, n in s.reads if t0 <= t <= t1)
    m = {'seconds': round(secs, 3), 'bytes': len(payload), 'lines': nl, 'MB_per_s': round(len(payload) / secs / 1e6, 2), 'lines_per_s': int(nl / secs) if nl else 0,
         'reads': len(sizes), 'read_size_median': pct(sizes, .5), 'bytes_per_16ms_p50': pct(ws, .5), 'bytes_per_16ms_p95': pct(ws, .95), 'bytes_per_16ms_max': ws[-1] if ws else 0,
         'lines_per_16ms_p95': round(pct(ws, .95) / (len(payload) / max(nl, 1)), 1) if nl else 0}
    print('      ' + ', '.join(f'{k}={v}' for k, v in m.items()), flush=True)
    return m

def seq_bytes(n): return sum(len(str(i)) + 2 for i in range(1, n + 1))
results = {'rate_bytes_per_s': a.rate, 'cols': a.cols, 'rows': a.rows, 'cases': {}}
print(f'== salida masiva por PTY {a.cols}x{a.rows}, lectura 16 KiB, consumidor ' + (f'limitado a {a.rate/1e6:.1f} MB/s' if a.rate else 'sin límite'), flush=True)
CASES = [
 ('yes|head -100000', 'yes 2>/dev/null | head -100000', 3 * 100000, 100000),
 ('seq 1 200000', 'seq 1 200000', seq_bytes(200000), 200000),
 ('línea de 1 MiB sin salto', "head -c 1048576 /dev/zero | tr '\\0' x; printf '\\n'", 1048576 + 2, 1),
 ('yes con ANSI (100000 líneas de 21 B)', "yes $'\\e[32mgreen\\e[0m text' 2>/dev/null | head -100000", 100000 * (len('\x1b[32mgreen\x1b[0m text') + 2), 100000),
]
for run in range(a.runs):
    s = Sess()
    try:
        for name, cmd, eb, el in CASES:
            m = run_case(s, f'[{run + 1}/{a.runs}] {name}', cmd, eb, el, timeout=180 if a.rate else 60)
            if m: results['cases'].setdefault(name, []).append(m)
        # Ctrl+C a mitad de un `yes` sin fin
        s.buf.clear(); s.reads.clear()
        s.send(b' yes\n')
        s.pump(lambda: len(s.buf) > 200000, 30)
        got = len(s.buf); t = time.perf_counter(); s.buf.clear(); s.reads.clear()
        s.send(b'\x03')
        ok = s.pump(lambda: s.mark.search(s.buf), 15)
        dt = (time.perf_counter() - t) * 1000
        over = sum(n for _, n in s.reads)
        check(f'[{run + 1}/{a.runs}] Ctrl+C en `yes` sin fin: corta y vuelve al prompt en <1 s', ok and dt < 1000, f'{dt:.0f} ms; {over/1e6:.2f} MB llegaron después del 0x03; antes llevaba {got/1e6:.2f} MB')
        s.buf.clear(); s.send(b' echo USABLE-$((6*7))\n')
        ok2 = s.pump(lambda: b'USABLE-42' in s.buf, 10)
        check(f'[{run + 1}/{a.runs}] tras Ctrl+C la shell sigue usable', ok2)
        results['cases'].setdefault('ctrl_c', []).append({'ms_to_prompt': round(dt), 'bytes_after_ctrl_c': over, 'usable': ok2})
    finally:
        s.close()
# resumen
print('\n== resumen (medianas de %d ejecuciones)' % a.runs)
summ = {}
for k, ms in results['cases'].items():
    if k == 'ctrl_c': summ[k] = {'ms_to_prompt_median': st.median(m['ms_to_prompt'] for m in ms), 'ms_to_prompt_max': max(m['ms_to_prompt'] for m in ms)}
    else: summ[k] = {f: st.median(m[f] for m in ms) for f in ms[0]}
    print(f'  {k}: {summ[k]}')
results['summary'] = summ
if a.json: json.dump(results, open(a.json, 'w'), indent=1, ensure_ascii=False)
print('== resultado:', 'todo PASS' if fails == 0 else f'{fails} FAIL')
sys.exit(1 if fails else 0)
