"""Piezas comunes de los bancos de pruebas de proot (, BUILD): línea de órdenes igual que la de la app
(full/.../linux/ProotCommand.kt, solo lectura), línea de arranque de ShellScripts.kt y preparación del rootfs.
Solo x86_64 y solo para probar en un PC; nada de esto va en el APK."""
import os, re, subprocess, sys, base64, shutil, tarfile, time

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, '..', '..'))
LINUXDIR = os.path.join(REPO, 'app/src/full/java/io/github/cyberdi3go/penguinshell/full/linux')
GUEST_PATH = '/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin'
USER = 'prueba'
HOST = 'debian'

def guest_env(home=None, user=USER):
    home = home or f'/home/{user}'
 # ProotCommand.GUEST_ENV + USER/LOGNAME (HOME cambia al del usuario)
    return [f'HOME={home}', 'TERM=xterm-256color', 'LANG=C.UTF-8', f'PATH={GUEST_PATH}',
            'GLIBC_TUNABLES=glibc.pthread.rseq=0', f'USER={user}', f'LOGNAME={user}']

def proot_argv(proot, rootfs, tail, user=USER, extra_flags=(), binds=('/dev', '/proc', '/sys'), link2symlink=True,
               kill_on_exit=True, ids='1000:1000'):
    """Igual que ProotCommand.build con usuario: [proot --kill-on-exit --link2symlink -i 1000:1000 -r R -b ... -w home env -i ENV tail]."""
    home = f'/home/{user}'
    argv = [proot] + (['--kill-on-exit'] if kill_on_exit else []) + (['--link2symlink'] if link2symlink else [])
    argv += ['-0'] if ids == 'root' else ['-i', ids]
    argv += list(extra_flags) + ['-r', rootfs]
    for b in binds: argv += ['-b', b]
    argv += ['-w', home if ids != 'root' else '/root', '/usr/bin/env', '-i'] + guest_env(home if ids != 'root' else '/root', user) + list(tail)
    return argv

def proot_env(loader, tmpdir, host=HOST, extra=None):
    e = {'PROOT_LOADER': loader, 'PROOT_TMP_DIR': tmpdir, 'PROOT_HOSTNAME': host, 'HOME': '/root',
         'TERM': 'xterm-256color', 'LANG': 'C.UTF-8', 'PATH': '/usr/bin:/bin'}
    e.update(extra or {})
    return e

def kt_unescape(s):
    out = []; i = 0
    while i < len(s):
        c = s[i]
        if c == '\\' and i + 1 < len(s):
            n = s[i + 1]; out.append({'n': '\n', 't': '\t', 'r': '\r'}.get(n, n)); i += 2
        else: out.append(c); i += 1
    return ''.join(out)

def tl_funcs():
    """ShellScripts.FUNCTIONS leídas de ShellScripts.kt (sin copiarlas a mano)."""
    src = open(os.path.join(LINUXDIR, 'ShellScripts.kt'), encoding='utf-8').read()
    body = src.split('private val FUNCS = listOf(', 1)[1].split(').joinToString(" ")', 1)[0]
    parts = [kt_unescape(m.group(1)) for m in re.finditer(r'^\s*"(.*)",\s*$', body, re.M)]
    return ' '.join(parts).replace('¤', '$')

def tl_init_line(nonce, cwd):
    """ShellScripts.init(nonce, cwdB64): prefijo + nonce + sufijo (copiado de suffix(); si cambia en Kotlin, revisar)."""
    b64 = base64.b64encode(cwd.encode()).decode()
    cd = f' cd -- "$(printf %s \'{b64}\' | base64 -d 2>/dev/null)" 2>/dev/null || cd;'
    suf = ('; case "$(HISTTIMEFORMAT= history 1 2>/dev/null)" in *__tl_n=*) history -d -1 2>/dev/null;; esac;'
           ' declare +x __tl_n; shopt -s histappend; HISTCONTROL="ignorespace${HISTCONTROL:+:$HISTCONTROL}"; PS1=; '
           + tl_funcs() + ' PROMPT_COMMAND=__tl_mark;' + cd + '\n')
    return (' __tl_n=' + nonce + suf).encode()

PROFILE = ("# PenguinShell: directorio actual (OSC 7) e historial al dia. Solo local.\n"
 "if [ -n \"$BASH_VERSION\" ]; then\n  __tl_prompt() { history -a; printf '\\033]7;file://localhost%s\\007' \"$PWD\"; }\n"
 "  HISTCONTROL=ignorespace\n  shopt -s histappend\n"
 "  case \";${PROMPT_COMMAND:-};\" in *\";__tl_prompt;\"*) ;; *) PROMPT_COMMAND=\"__tl_prompt${PROMPT_COMMAND:+;$PROMPT_COMMAND}\" ;; esac\nfi\n")
BASHRC_BLOCK = ("# >>> PenguinShell >>>\nif [ -n \"$PS1\" ]; then PS1='\\u@" + HOST + ":\\w\\$ '; fi\nshopt -s histappend\n"
 "case \":${HISTCONTROL-}:\" in *:ignorespace:*|*:ignoreboth:*) ;; *) HISTCONTROL=\"ignorespace${HISTCONTROL:+:$HISTCONTROL}\";; esac\n"
 "# <<< PenguinShell <<<\n")
SU = "#!/bin/sh\n# PenguinShell: su -> sudo -i\ncase \"$#:${1-}\" in 0:|1:-|1:-l|1:--login) exec sudo -i ;; *) exec /usr/bin/su \"$@\" ;; esac\n"

def sh(cmd, **kw):
    return subprocess.run(cmd, shell=isinstance(cmd, str), **kw)

def prep_rootfs(proot, loader, tmpdir, tar, rootfs, extras, log):
    """Rootfs como el de la app tras el alta: Debian + sudo + ca-certificates [+ bash-completion procps libterm-readline-gnu-perl],
    usuario `prueba` (uid 1000, grupo sudo) y los ficheros de Bootstrap/LinuxMigration. Necesita red (apt oficial de Debian)."""
    if os.path.isdir(rootfs): shutil.rmtree(rootfs)
    os.makedirs(rootfs); os.makedirs(tmpdir, exist_ok=True)
    sh(['tar', 'xzf', tar, '-C', rootfs, '--no-same-owner', '--exclude=dev/*'], check=True)
    pk = 'sudo ca-certificates' + (' bash-completion procps libterm-readline-gnu-perl' if extras else '')
    script = ('set -e; export DEBIAN_FRONTEND=noninteractive; apt-get update -q; '
              f'apt-get install -y -q --no-install-recommends {pk}; '
              f'id -u {USER} >/dev/null 2>&1 || useradd -m -u 1000 -U -s /bin/bash -G sudo {USER}; '
              'echo "debconf debconf/frontend select Teletype" | debconf-set-selections; apt-get clean')
    env = proot_env(loader, tmpdir)
    with open(log, 'wb') as lf:
        r = subprocess.run([proot, '--kill-on-exit', '--link2symlink', '-0', '-r', rootfs, '-b', '/dev', '-b', '/proc', '-b', '/sys', '-w', '/root',
                            '/usr/bin/env', '-i', 'HOME=/root', 'TERM=dumb', 'LANG=C.UTF-8', f'PATH={GUEST_PATH}', 'GLIBC_TUNABLES=glibc.pthread.rseq=0',
                            '/bin/sh', '-c', script], env=env, stdin=subprocess.DEVNULL, stdout=lf, stderr=subprocess.STDOUT, timeout=1500)
    if r.returncode != 0: raise SystemExit(f'prep {rootfs}: apt falló (ver {log})')
    def w(rel, text, mode=0o644):
        p = os.path.join(rootfs, rel); os.makedirs(os.path.dirname(p), exist_ok=True)
        if os.path.lexists(p): os.unlink(p)
        open(p, 'w').write(text); os.chmod(p, mode)
    w('etc/hostname', HOST + '\n'); w('etc/hosts', f'127.0.0.1 localhost\n127.0.1.1 {HOST}\n::1 localhost ip6-localhost ip6-loopback\n')
    w('etc/resolv.conf', 'nameserver 9.9.9.9\nnameserver 1.1.1.1\n'); w('etc/profile.d/tl-cwd.sh', PROFILE)
    rc = os.path.join(rootfs, 'etc/bash.bashrc'); t = open(rc).read()
    open(rc, 'w').write(t.rstrip('\n') + '\n' + BASHRC_BLOCK)
    w('etc/sudoers.d/90-tl-user', f'Defaults !use_pty\n{USER} ALL=(ALL:ALL) ALL\n', 0o440)
    w('usr/local/bin/su', SU, 0o755)
    w('usr/sbin/policy-rc.d', '#!/bin/sh\nexit 101\n', 0o755)
    os.makedirs(os.path.join(rootfs, 'tmp'), exist_ok=True)

def drop_caches(paths):
    """Caché fría sin ser root: posix_fadvise(DONTNEED) en cada fichero (descarta las páginas limpias del caché de páginas).
    No vacía el caché de dentries/inodos, y el host/hipervisor puede tener el suyo; es una cota fría 'razonable', no la del flash del móvil."""
    n = 0
    for base in paths:
        if os.path.isfile(base): files = [base]
        else: files = (os.path.join(d, f) for d, _, fs in os.walk(base) for f in fs)
        for f in files:
            try:
                if os.path.islink(f): continue
                fd = os.open(f, os.O_RDONLY)
                try: os.posix_fadvise(fd, 0, 0, os.POSIX_FADV_DONTNEED); n += 1
                finally: os.close(fd)
            except OSError: pass
    return n

# --- Port literal de Sha512Crypt.hash (Kotlin, ); verificado contra 'openssl passwd -6' ---
import hashlib, sys
ITOA="./0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
def sha512_crypt(p,salt,rounds=5000):
    s=salt[:16].encode(); M=hashlib.sha512
    b=M(p+s+p).digest()
    m=M(); m.update(p); m.update(s)
    n=len(p)
    while n>64: m.update(b[:64]); n-=64
    m.update(b[:n]); n=len(p)
    while n>0:
        m.update(b[:64] if n&1 else p); n>>=1
    a=m.digest()
    m=M()
    for _ in p: m.update(p)
    dp=m.digest(); pB=bytes(dp[i%64] for i in range(len(p)))
    m=M()
    for _ in range(16+a[0]): m.update(s)
    ds=m.digest(); sB=bytes(ds[i%64] for i in range(len(s)))
    for i in range(rounds):
        m=M()
        m.update(pB if i&1 else a[:64])
        if i%3: m.update(sB)
        if i%7: m.update(pB)
        m.update(a[:64] if i&1 else pB)
        a=m.digest()
    out="$6$"+salt[:16]+"$"
    def b64(b2,b1,b0,l):
        w=(a[b2]<<16)|(a[b1]<<8)|a[b0]; r=""
        for _ in range(l): r+=ITOA[w&63]; w>>=6
        return r
    order=[0,21,42,22,43,1,44,2,23,3,24,45,25,46,4,47,5,26,6,27,48,28,49,7,50,8,29,9,30,51,31,52,10,53,11,32,12,33,54,34,55,13,56,14,35,15,36,57,37,58,16,59,17,38,18,39,60,40,61,19,62,20,41]
    i=0
    while i<63: out+=b64(order[i],order[i+1],order[i+2],4); i+=3
    w=a[63]; 
    for _ in range(2): out+=ITOA[w&63]; w>>=6
    return out

def app_account(rootfs, user, password, last_change_days=None):
    """Alta del usuario como GuestAccounts.create (host, sin useradd): passwd 'user:x:1000:1000::/home/user:/bin/bash',
    shadow con el hash $6$ calculado aparte, root bloqueado con '!', grupo sudo con el usuario. Ficheros del host (0600/0644)."""
    import random
    days = last_change_days if last_change_days is not None else int(time.time() // 86400)
    salt = ''.join(random.SystemRandom().choice(ITOA) for _ in range(16))
    h = sha512_crypt(password.encode(), salt)
    def rw(name, f, mode):
        p = os.path.join(rootfs, 'etc', name)
        if not os.path.isfile(p): return
        lines = [l for l in open(p).read().split('\n') if l.strip()]
        lines = f(lines); tmp = p + '.tl-new'
        open(tmp, 'w').write('\n'.join(lines) + '\n'); os.chmod(tmp, mode); os.replace(tmp, p)
    def nm(l): return l.split(':')[0]
    def lock(l):
        f = l.split(':')
        if f[0] == 'root' and len(f) > 1: f[1] = f[1] if f[1].startswith('!') else ('!' if f[1] in ('*', '') else '!' + f[1])
        return ':'.join(f)
    def members(l):
        f = l.split(':')
        if len(f) >= 4 and f[0] == 'sudo':
            m = [x for x in f[3].split(',') if x and x != user] + [user]; f[3] = ','.join(m)
        return ':'.join(f)
    rw('group', lambda ls: [members(l) for l in ls if nm(l) != user and l.split(':')[2] != '1000'] + [f'{user}:x:1000:'], 0o644)
    rw('gshadow', lambda ls: [members(l) for l in ls if nm(l) != user] + [f'{user}:!::'], 0o600)
    rw('shadow', lambda ls: [lock(l) for l in ls if nm(l) != user] + [f'{user}:{h}:{days}:0:99999:7:::'], 0o600)
    rw('passwd', lambda ls: [l for l in ls if nm(l) != user] + [f'{user}:x:1000:1000::/home/{user}:/bin/bash'], 0o644)
