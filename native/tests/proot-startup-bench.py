#!/usr/bin/env python3
"""Banco del arranque de Linux (PLAN §24.2.7,, BUILD). x86_64 con el proot de los parches del freeze; mide con N repeticiones y mediana:
  host:    l2s-repair.sh (script) y réplica Java de L2sRepair + Bootstrap.apply + migración (BootstrapBench.java)
  proot:   hasta un `true`; hasta `bash -c true`, `bash -l -c true`, `bash -l -i -c exit`; y por PTY hasta el prompt de la app
           (bash -l con la línea de ShellScripts.init escrita al arrancar -> primera marca OSC 6973), más el coste de cada prompt posterior
  cache:   caliente y 'fría' (posix_fadvise DONTNEED sobre rootfs y binarios; sin ser root no se puede vaciar dentries)
  reparto: xtrace de `bash -l` con marcas de tiempo -> tiempo por fichero de arranque y nº de órdenes externas (fork+exec bajo ptrace)
  nativo:  variaciones de proot (sin binds, sin --link2symlink, sin --kill-on-exit, PROOT_NO_SECCOMP) con su ganancia
Cifras de un PC x86_64 con ext4 en virtio: sirven para repartir el tiempo y comparar variantes, NO son las del móvil (ptrace y flash más lentos).
Uso: proot-startup-bench.py --proot P --loader L --work /tmp/tl-bench --out DIR [-n 15] [--cold-n 7] [--variants base,extras]
     [--rootfs-base R] [--rootfs-extras R] [--tar rootfs.tar.gz (para preparar los rootfs si faltan)] [--skip-java]"""
import argparse, json, os, re, select, shutil, statistics as st, struct, subprocess, sys, termios, fcntl, time, secrets, pty
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tl_bench_common as c

ap = argparse.ArgumentParser()
ap.add_argument('--proot', required=True); ap.add_argument('--loader', required=True)
ap.add_argument('--work', default='/tmp/tl-bench'); ap.add_argument('--out', default=os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench-out'))
ap.add_argument('-n', type=int, default=15); ap.add_argument('--cold-n', type=int, default=7)
ap.add_argument('--variants', default='base,extras')
ap.add_argument('--rootfs-base'); ap.add_argument('--rootfs-extras'); ap.add_argument('--tar', default='/tmp/repro/rootfs.tar.gz')
ap.add_argument('--skip-java', action='store_true'); ap.add_argument('--skip-native-variants', action='store_true')
a = ap.parse_args()
os.makedirs(a.out, exist_ok=True); tmpd = os.path.join(a.work, 'tmp'); os.makedirs(tmpd, exist_ok=True)
ROOTS = {'base': a.rootfs_base or f'{a.work}/base/rootfs', 'extras': a.rootfs_extras or f'{a.work}/extras/rootfs'}
variants = a.variants.split(',')
for v in variants:
    if not os.path.isdir(ROOTS[v] + '/usr/bin'):
        print(f'preparando rootfs {v} en {ROOTS[v]} (necesita red: apt oficial de Debian)…', flush=True)
        c.prep_rootfs(a.proot, a.loader, tmpd, a.tar, ROOTS[v], v == 'extras', f'{a.out}/prep-{v}.log')
ENV = c.proot_env(a.loader, tmpd)
R = {}   # resultados
def med(x): return round(st.median(x), 1)
def summ(x): return {'median_ms': med(x), 'min_ms': round(min(x), 1), 'max_ms': round(max(x), 1), 'n': len(x), 'all_ms': [round(v, 1) for v in x]}
def cold(v): return c.drop_caches([ROOTS[v], a.proot, a.loader, os.path.dirname(a.proot) + '/libtalloc.so', os.path.join(c.HERE, 'l2s-repair.sh')])

def timed(argv, env=None, stdin=subprocess.DEVNULL):
    t = time.perf_counter(); r = subprocess.run(argv, env=env, stdin=stdin, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); return (time.perf_counter() - t) * 1000, r.returncode

def pty_prompt(argv, env, prompts=0, init=True, timeout=60):
    """Arranca como la app (pty 80x24, línea de init escrita nada más arrancar). Devuelve ms hasta el primer byte, el PS1 y la primera marca,
    y la lista de ms de `prompts` prompts posteriores (orden ` true`)."""
    nonce = secrets.token_hex(8)
    t0 = time.perf_counter(); pid, fd = pty.fork()
    if pid == 0: os.execve(argv[0], argv, env)
    fcntl.ioctl(fd, termios.TIOCSWINSZ, struct.pack('HHHH', 24, 80, 0, 0))
    if init: os.write(fd, c.tl_init_line(nonce, '/home/' + c.USER))
    buf = b''; res = {}
    mark = re.compile(rb'\x1b\]6973;' + nonce.encode() + rb';p;')
    def wait(rx, to=timeout):
        nonlocal buf
        end = time.perf_counter() + to
        while time.perf_counter() < end:
            m = rx.search(buf)
            if m: buf = buf[m.end():]; return time.perf_counter()
            r, _, _ = select.select([fd], [], [], 0.05)
            if r:
                try: d = os.read(fd, 65536)
                except OSError: return None
                if not d: return None
                if 'first_byte_ms' not in res: res['first_byte_ms'] = (time.perf_counter() - t0) * 1000
                buf += d
        return None
    t1 = wait(mark if init else re.compile(rb'\$ $'))
    res['first_prompt_ms'] = (t1 - t0) * 1000 if t1 else None
    lat = []
    for _ in range(prompts if t1 else 0):
        ts = time.perf_counter(); os.write(fd, b' true\n'); t2 = wait(mark)
        if t2: lat.append((t2 - ts) * 1000)
    res['prompt_latency_ms'] = lat
    try: os.write(fd, b' exit\n')
    except OSError: pass
    time.sleep(0.05)
    try: os.kill(pid, 9)
    except OSError: pass
    try: os.waitpid(pid, 0)
    except OSError: pass
    os.close(fd)
    return res

def pa(v, tail, **kw):   # argv de proot como la app
    return c.proot_argv(a.proot, ROOTS[v], tail, **kw)

CASES = {
  'proot_true':           lambda v: ('t', pa(v, ['/bin/true'])),
  'proot_bash_c_true':    lambda v: ('t', pa(v, ['/bin/bash', '-c', 'true'])),
  'proot_bash_lc_true':   lambda v: ('t', pa(v, ['/bin/bash', '-l', '-c', 'true'])),
  'proot_bash_lic_exit':  lambda v: ('t', pa(v, ['/bin/bash', '-l', '-i', '-c', 'exit'])),
}
for v in variants:
    R[v] = {}
    for cache in ('warm', 'cold'):
        n = a.n if cache == 'warm' else a.cold_n
        D = R[v][cache] = {}
        # --- l2s-repair.sh (host)
        xs = []
        for i in range(n + (1 if cache == 'warm' else 0)):
            if cache == 'cold': cold(v)
            ms, rc = timed(['/bin/sh', os.path.join(c.HERE, 'l2s-repair.sh'), ROOTS[v]])
            if i or cache == 'cold': xs.append(ms)
        D['l2s_repair_sh'] = summ(xs)
        # --- proot hasta true / bash
        for name, f in CASES.items():
            xs = []
            for i in range(n + (1 if cache == 'warm' else 0)):
                if cache == 'cold': cold(v)
                kind, argv = f(v)
                ms, rc = timed(argv, ENV)
                if rc not in (0,): print(f'  aviso {name} {v} rc={rc}', flush=True)
                if i or cache == 'cold': xs.append(ms)
            D[name] = summ(xs)
        # --- por PTY hasta el prompt de la app; y el suelo (bash sin rc)
        for name, tail, init in (('pty_prompt_app', ['/bin/bash', '-l'], True), ('pty_prompt_floor_norc', ['/bin/bash', '--noprofile', '--norc', '-i'], True)):
            fb, p1, ps, lat = [], [], [], []
            for i in range(n + (1 if cache == 'warm' else 0)):
                if cache == 'cold': cold(v)
                r = pty_prompt(pa(v, tail), ENV, prompts=(5 if name == 'pty_prompt_app' and cache == 'warm' and i else 0), init=init)
                if r['first_prompt_ms'] is None: print(f'  aviso: {name} {v} sin prompt', flush=True); continue
                if i or cache == 'cold':
                    fb.append(r['first_byte_ms']); p1.append(r['first_prompt_ms']); lat += r['prompt_latency_ms']
            D[name] = summ(p1); D[name]['first_byte_median_ms'] = med(fb) if fb else None
            if lat: D[name]['next_prompt_latency'] = summ(lat)
        print(f'[{v}/{cache}] ' + ', '.join(f"{k}={d['median_ms']}" for k, d in D.items()), flush=True)

# --- reparto de bash -l (xtrace con marcas de tiempo), solo 'extras' si existe
def xtrace(v):
    """bash -l -i con PS4 = marca de tiempo + fichero; devuelve (ms por fichero [tiempo propio], nº de órdenes externas, nº de líneas)."""
    argv = pa(v, ['PS4=+@@${EPOCHREALTIME}@${BASH_SOURCE[0]}@${LINENO}@ ', '/bin/bash', '-l', '-x'])
    nonce = secrets.token_hex(8); pid, fd = pty.fork()
    if pid == 0: os.execve(argv[0], argv, ENV)
    fcntl.ioctl(fd, termios.TIOCSWINSZ, struct.pack('HHHH', 24, 80, 0, 0))
    os.write(fd, c.tl_init_line(nonce, '/home/' + c.USER)); out = b''; end = time.time() + 60
    mark = re.compile(rb'\x1b\]6973;' + nonce.encode() + rb';p;')
    while time.time() < end and not mark.search(out):
        r, _, _ = select.select([fd], [], [], 0.1)
        if r:
            try: out += os.read(fd, 65536)
            except OSError: break
    try: os.kill(pid, 9)
    except OSError: pass
    os.waitpid(pid, 0); os.close(fd)
    bi = set(subprocess.run(c.proot_argv(a.proot, ROOTS[v], ['/bin/bash', '-c', 'compgen -b; compgen -k']), env=ENV, capture_output=True, text=True).stdout.split())
    txt = out.decode('utf-8', 'replace').replace('\r', '')
    rows = []
    for l in txt.split('\n'):
        m = re.match(r'(\++)@@(\d+\.\d+)@([^@]*)@(\d*)@ ?(.*)', l)
        if m: rows.append((len(m.group(1)), float(m.group(2)), m.group(3) or '(shell)', m.group(5)))
    cut = next((i for i, r in enumerate(rows) if r[3].startswith('__tl_n=')), len(rows))
    rows = rows[:cut]
    by = {}; ext = {}
    for i in range(len(rows) - 1):
        d = (rows[i + 1][1] - rows[i][1]) * 1000; by[rows[i][2]] = by.get(rows[i][2], 0) + d
        w = rows[i][3].split(' ')[0] if rows[i][3] else ''
        if w and w not in bi and re.match(r'^[a-z][\w.-]*$', w) and w not in ('then', 'else', 'fi', 'do', 'done', 'esac', 'case', 'if', 'for', 'while'):
            if any(os.path.exists(f'{ROOTS[v]}/{p}/{w}') for p in ('usr/bin', 'bin', 'usr/sbin', 'sbin')): ext[w] = ext.get(w, 0) + 1
    total = (rows[-1][1] - rows[0][1]) * 1000 if rows else 0
    return {'trace_total_ms': round(total, 1), 'lines': len(rows), 'self_ms_by_file': {k: round(x, 1) for k, x in sorted(by.items(), key=lambda kv: -kv[1])[:12]},
            'external_commands': dict(sorted(ext.items(), key=lambda kv: -kv[1])), 'external_total': sum(ext.values())}
R['xtrace'] = {v: xtrace(v) for v in variants}
for v in variants: print('xtrace', v, json.dumps(R['xtrace'][v], ensure_ascii=False), flush=True)

# --- variantes nativas de proot (warm, rootfs 'extras' si está)
if not a.skip_native_variants:
    v = 'extras' if 'extras' in variants else variants[-1]
    R['native_variants'] = {}
    VAR = {'default': {}, 'sin_binds_dev_proc_sys': {'binds': ()}, 'solo_bind_dev_y_proc': {'binds': ('/dev', '/proc')},
           'sin_link2symlink': {'link2symlink': False}, 'sin_kill_on_exit': {'kill_on_exit': False}}
    for name, kw in VAR.items():
        xs = []; ps = []
        for i in range(a.n + 1):
            ms, rc = timed(pa(v, ['/bin/true'], **kw), ENV)
            if i: xs.append(ms)
        for i in range(a.n + 1):
            r = pty_prompt(pa(v, ['/bin/bash', '-l'], **kw), ENV)
            if i and r['first_prompt_ms']: ps.append(r['first_prompt_ms'])
        R['native_variants'][name] = {'true': summ(xs), 'prompt': summ(ps) if ps else None}
    xs = []; ps = []
    env2 = dict(ENV, PROOT_NO_SECCOMP='1')
    for i in range(a.n + 1):
        ms, rc = timed(pa(v, ['/bin/true']), env2)
        if i: xs.append(ms)
    for i in range(a.n + 1):
        r = pty_prompt(pa(v, ['/bin/bash', '-l']), env2)
        if i and r['first_prompt_ms']: ps.append(r['first_prompt_ms'])
    R['native_variants']['PROOT_NO_SECCOMP=1 (solo informativo, sin acelerar)'] = {'true': summ(xs), 'prompt': summ(ps) if ps else None}
    for k, d in R['native_variants'].items(): print('native', k, 'true', d['true']['median_ms'], 'prompt', d['prompt']['median_ms'] if d['prompt'] else None, flush=True)
json.dump(R, open(os.path.join(a.out, 'startup-bench.json'), 'w'), indent=1, ensure_ascii=False)
print('escrito', os.path.join(a.out, 'startup-bench.json'))
