#!/usr/bin/env python3
"""Verify the assembled APK against the checked-out, pinned release inputs."""
import hashlib, os, re, subprocess, sys, zipfile, struct, tarfile
from pathlib import Path
if not __debug__: raise RuntimeError("Run with Python assertions enabled")
apk=Path(sys.argv[1]).absolute()
home=Path(__file__).resolve().parents[1]
tools=Path(os.environ["ANDROID_HOME"])/'build-tools/36.0.0'
def run(*a):
    return subprocess.check_output(a,text=True)
def digest(f):
    with f.open('rb') as r: return hashlib.file_digest(r,'sha256').hexdigest()
isolated='--isolated' in sys.argv
package='org.nivoshell.penguinshell.xfce.'+('beta' if isolated else 'lab')
label='Penguin Shell 2.1.0 Beta'
badging=run(tools/'aapt2','dump','badging',apk)
print(badging.splitlines()[0])
assert f"name='{package}' versionCode='55' versionName='2.1.0-beta'" in badging
assert "minSdkVersion:'29'" in badging and "targetSdkVersion:'36'" in badging
assert "application-debuggable" not in badging and "native-code: 'arm64-v8a'" in badging
assert f"application-label:'{label}'" in badging
manifest=run(tools/'aapt2','dump','xmltree',apk,'--file','AndroidManifest.xml')
assert any('android:extractNativeLibs(' in ln and ln.endswith('=true') for ln in manifest.splitlines())
for flag in ('allowBackup','usesCleartextTraffic'):
    assert any(('android:'+flag+'(' in ln and ln.endswith('=false')) for ln in manifest.splitlines()), flag
assert sum('android:exported(' in l and l.endswith('=true') for l in manifest.splitlines())==1
perms=set(re.findall(r"uses-permission: name='([^']+)'",badging))
print('Permissions:',sorted(perms))
allowed={'android.permission.EXPAND_STATUS_BAR','android.permission.BIND_APPWIDGET','android.permission.REQUEST_DELETE_PACKAGES','android.permission.INTERNET','android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_SPECIAL_USE','android.permission.VIBRATE',package+'.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'}
assert perms==allowed and 'android.permission.INTERNET' in perms
with zipfile.ZipFile(apk) as z:
    assert hashlib.sha256(z.read('assets/packages-arm64.txt')).hexdigest()=='077dd8a80a0f59000ec3a90d626aaae92560eb6943bca5366aa4ebc7de75f4ee'
    names=z.namelist()
    assert len(names)==len(set(names)) and not z.testzip()
    assert all(not n.startswith('/') and '..' not in n.split('/') for n in names)
    assert not any(n.lower().endswith(('.pem','.keystore','.jks','.cms','.p12','.apk')) for n in names)
    assert sum(n.startswith('classes') and n.endswith('.dex') for n in names)==1
    dex=z.read('classes.dex')
    for symbol in [b'Lorg/nivoshell/penguinshell/full/pty/TlPty;',b'Lorg/nivoshell/penguinshell/flavor/FullExtension;',b'debian-ui',b'display.sock']:
        assert symbol in dex,symbol
    for name in names:
        if name.startswith(('assets/debian.tgz','assets/programs.tar','lib/')): continue
        data=z.read(name).lower()
        assert all(m not in data for m in (b'begin private key',b'begin rsa private key',b'/home/runner/',b'gradle_user_home',b'nivo-gnome',b'google-analytics.com',b'crashlytics.com')),name
    libs=home/'app/src/full/jniLibs/arm64-v8a'
    expected={p.name:digest(p) for p in libs.glob('*.so')}
    # Google Maven, androidx.graphics:graphics-path:1.0.1, jni/arm64-v8a.
    expected['libandroidx.graphics.path.so']='41e9a793c43a0f4fddb19e33f346bace464f30f888ba7b9eaf96294ea115bfb6'
    assert set(n for n in names if n.startswith('lib/'))=={'lib/arm64-v8a/'+n for n in expected}
    for lib,sha in expected.items():
        b=z.read('lib/arm64-v8a/'+lib)
        assert hashlib.sha256(b).hexdigest()==sha,lib
        assert b[:6]==b'\x7fELF\x02\x01' and struct.unpack_from('<H',b,18)[0]==183
        ph=struct.unpack_from('<Q',b,32)[0]
        size,count=struct.unpack_from('<HH',b,54)
        for i in range(count):
            off=ph+i*size
            kind,flags=struct.unpack_from('<II',b,off)
            if kind==1:
                assert flags&3!=3 and struct.unpack_from('<Q',b,off+48)[0]>=16384
            if kind==0x6474e551: assert not flags&1
    for f in (home/'app/src/full/assets/desk').iterdir():
        assert z.read('assets/desk/'+f.name)==f.read_bytes()
    item=z.getinfo('assets/debian.tgz')
    assert item.compress_type==zipfile.ZIP_STORED
    with z.open(item) as f: sha=hashlib.file_digest(f,'sha256').hexdigest()
    assert sha==z.read('assets/debian.tgz.sha256').decode().strip()
    assert sha==digest(home/'app/src/full/assets/debian.tgz')
    # Sound and browser: exactly the packages of the inventory, as Debian signed them.
    extra=z.getinfo('assets/programs.tar')
    assert extra.compress_type==zipfile.ZIP_STORED
    programs={}
    with z.open(extra) as stream,tarfile.open(fileobj=stream,mode='r|') as pack:
        for member in pack:
            assert member.isfile() and re.fullmatch(r'Packages|[a-z0-9][a-z0-9.+-]*[.]deb',member.name),member.name
            data=pack.extractfile(member).read()
            if member.name!='Packages': programs[member.name[:-4]]=hashlib.sha256(data).hexdigest()
    assert programs=={l.split('\t')[0]:l.split('\t')[4] for l in (home/'packaging/programs.tsv').read_text().splitlines()}
    # Check the image inside the actual APK, without unpacking it to the host.
    inventory=home/'packages-built.tsv'
    if not inventory.exists(): inventory=home/'packaging/packages.tsv'
    pending={'etc/passwd','etc/shadow','usr/share/penguinshell/packages.tsv'}
    banned={'etc/machine-id','etc/hostname','etc/resolv.conf','var/lib/dbus/machine-id','root/.bash_history'}
    with z.open(item) as stream,tarfile.open(fileobj=stream,mode='r|gz') as root:
        for member in root:
            name=member.name
            assert name not in banned and not name.startswith(('home/', 'root/.ssh/', 'root/.gnupg/')),name
            assert not re.search(r'/id_(rsa|ed25519)$|/ssh_host_.*_key$|/privkey.pem$|/\.env$',name),name
            if name in pending:
                pending.remove(name)
                assert member.isfile() and member.size<2**20
                data=root.extractfile(member).read()
                if name=='etc/passwd':
                    assert not any(1000<=int(l.split(b':')[2])<65534 for l in data.splitlines())
                elif name=='etc/shadow':
                    assert all(l.split(b':')[1][:1] in (b'!',b'*') for l in data.splitlines())
                else:
                    assert data==inventory.read_bytes()
    assert not pending
    print("Debian checksum",sha)
subprocess.run([tools/'zipalign','-c','-P','16','4',apk],check=True)
if '--unsigned' not in sys.argv:
    # Android 10+ uses v3. Extend the verifier's SDK range in a second pass so
    # apksigner also checks the v2 block. This does not change the manifest.
    actual=run(tools/'apksigner','verify','--verbose','--print-certs',apk)
    assert 'Verified using v3 scheme (APK Signature Scheme v3): true' in actual
    assert 'Number of signers: 1' in actual
    both=run(tools/'apksigner','verify','--min-sdk-version','24','--verbose','--print-certs',apk)
    for n in (2,3): assert f'Verified using v{n} scheme (APK Signature Scheme v{n}): true' in both
    if isolated:
        assert 'certificate SHA-256 digest: 47c89dee632b95cedcfbdd7e4a6322b6edbba106b9800968da1ef730547d8f88' in both
    print(both)
print("Verified",digest(apk),apk.stat().st_size)
