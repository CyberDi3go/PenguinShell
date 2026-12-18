"""Generate missing private test recordings from real PTYs, without user input."""
import os,pty,sys,termios,struct,time,select,tempfile,pathlib,signal
from pathlib import Path
target=Path(sys.argv[1]).absolute()
target.mkdir(parents=True,exist_ok=True)
def start(cmd):
    pid,fd=pty.fork()
    if pid==0:
        termios.tcsetwinsize(0,(20,40))
        os.execvpe(cmd[0],cmd,dict(PATH='/usr/bin:/bin',HOME=os.getcwd(),LC_ALL='C.UTF-8',TERM='xterm-256color',PS1='',PS2='',HISTFILE='/dev/null',INPUTRC='/dev/null'))
    return pid,fd

def read(fd,t):
    b=b''
    until=time.monotonic()+t
    while time.monotonic()<until and select.select([fd],[],[],max(0,until-time.monotonic()))[0]:
        try: chunk=os.read(fd,65536)
        except OSError: break
        if not chunk: break
        b+=chunk
    return b

def editors():
    d=target/'tui25'
    d.mkdir(exist_ok=True)
    for name,args in [('nano',['nano','--ignorercfiles','prueba.txt']),('vim',['vim','-Nu','NONE','-i','NONE','-n','--cmd','set ruler','prueba.txt'])]:
        if name=='vim' and not Path('/usr/bin/vim').exists(): args[0]='vim.tiny'
        pid,fd=start(args)
        with (d/(name+'.chunks')).open('wb') as out:
            def capture(t=.35):
                b=read(fd,t)
                if b: out.write(struct.pack('>I',len(b))+b)
            capture(1)
            msg='hola mundo áé €'.encode()
            os.write(fd,msg if name=='nano' else b'i'+msg+b'\r')
            capture()
            if name=='vim': os.write(fd,b'\x1b'); capture(1.2)
            for cols,rows in [(40,12),(40,20),(97,31)]:
                out.write(struct.pack('>iHH',-1,cols,rows))
                termios.tcsetwinsize(fd,(rows,cols))
                capture(.5)
            if name=='nano':
                os.write(fd,b'\x18'); capture(); os.write(fd,b'n')
            else: os.write(fd,b':q!\r')
            capture(.7)
        os.close(fd)
        assert os.waitpid(pid,0)[1]==0,name
        b=(d/(name+'.chunks')).read_bytes()
        print(name,len(b),b.count(b'\x1b[?1049h'),b.count(b'\x1b[?1049l'))

def readline():
    import pyte
    d=target/'pty-capturas'
    d.mkdir(exist_ok=True)
    commands=[b'echo ok',b'echo hola',b'echo err\x7f\x7fr',b'echo ab\x1b[Dc',b'echo test\x01\x05',b'echo hola\x17ok',b'echo yes\x15echo no',b'echo a\t',b'false',b'true',b'pwd',b'cd /does-not-exist',b'printf "hola\\n"',b'printf "a\\rb\\n"',b'printf "a\\bb\\n"',b'printf "abc\\033[K\\n"',b'echo 1234567890123456789012345678901234567890123456',b'echo borrar\x0c',b'echo a\x01\x05\x02Z',b'echo a\x02\x0b',b'echo $TERM',b'echo A && echo B',b'echo abcd\x02\x02\x04',b'echo case\x1b[D\x1b[C',b'echo final']
    with (d/'PANTALLAS.txt').open('w') as oracle:
        for cols,rows in [(40,20),(97,31)]:
            pid,fd=start(['/bin/bash','--noprofile','--norc','-i'])
            read(fd,.25)
            termios.tcsetwinsize(fd,(rows,cols)); read(fd,.1)
            for mode in ['line','split']:
                for i,cmd in enumerate(commands):
                    os.write(fd,b'\x0c');read(fd,.04)
                    if mode=='split':
                        os.write(fd,cmd[:3]);time.sleep(.02);cmd=cmd[3:]
                    os.write(fd,cmd+b'\r')
                    data=read(fd,.10)
                    assert data
                    name=f'readline-{cols}x{rows}-{mode}-{i}'
                    (d/(name+'.bin')).write_bytes(data)
                    screen=pyte.Screen(cols,rows)
                    pyte.ByteStream(screen).feed(data)
                    lines=[line.rstrip() for line in screen.display]
                    while lines and not lines[-1]: lines.pop()
                    print(f'=== {name}  (cursor fila {screen.cursor.y} col {screen.cursor.x})',file=oracle)
                    for line in lines: print('|'+line,file=oracle)
            os.write(fd,b'exit\r');read(fd,.1);os.close(fd);os.waitpid(pid,0)
    print('100 PTY captures with pyte reference')
with tempfile.TemporaryDirectory() as home:
    os.chdir(home)
    editors()
    if len(sys.argv)==2: readline()
