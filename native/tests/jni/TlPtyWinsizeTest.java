import io.github.cyberdi3go.penguinshell.full.pty.TlPty;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/**
 * Prueba JNI de libtlpty.so (x86_64) con proot: spawn(rows, cols) -> resize(fd, rows, cols) -> `stty size`, `tput cols`, `$COLUMNS`
 * y SIGWINCH dentro del guest. Orden de argumentos como lo llama la app: TlPty.resize(fd, rows, cols).
 * Uso: java --add-opens java.base/java.io=ALL-UNNAMED -Djava.library.path=<carpeta con libtlpty.so> -cp <clases> TlPtyWinsizeTest <proot> <loader> <rootfs> <tmpdir>
 */
public class TlPtyWinsizeTest {
    static InputStream in; static OutputStream out; static StringBuilder buf = new StringBuilder();
    static int fails = 0;
    static FileDescriptor fdOf(int n) throws Exception {
        FileDescriptor d = new FileDescriptor(); Field f = FileDescriptor.class.getDeclaredField("fd"); f.setAccessible(true); f.setInt(d, n); return d;
    }
    static String until(String re, int ms) throws Exception {
        Pattern p = Pattern.compile(re, Pattern.DOTALL); long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            Matcher m = p.matcher(buf);
            if (m.find()) { String s = m.group(); buf.delete(0, m.end()); return s; }
            if (in.available() > 0) { byte[] b = new byte[8192]; int n = in.read(b); if (n > 0) buf.append(new String(b, 0, n, StandardCharsets.UTF_8).replaceAll("\u001b\\[[0-9;?]*[a-zA-Z]|\u001b\\][^\u0007]*\u0007|\r", "")); }
            else Thread.sleep(10);
        }
        return null;
    }
    static void send(String s) throws Exception { out.write(s.getBytes(StandardCharsets.UTF_8)); out.flush(); }
    static void check(String name, String got, String want) {
        boolean ok = want.equals(got); if (!ok) fails++;
        System.out.println((ok ? "PASS  " : "FAIL  ") + name + (ok ? "" : " (esperado '" + want + "', salió '" + got + "')"));
    }
    /** Corre una orden y devuelve la salida entre marcas. */
    static String run(String cmd) throws Exception {
        send(" " + cmd + "; echo FIN-$?\n");
        String s = until("(?s).*FIN-\\d+", 15000);
        if (s == null) return null;
        String body = s.replaceAll("FIN-\\d+\\s*$", "").trim();
        int i = body.lastIndexOf('\n');   // el eco de la orden va antes; la salida es la última línea
        return (i >= 0 ? body.substring(i + 1) : body).trim();
    }
    public static void main(String[] a) throws Exception {
        String proot = a[0], loader = a[1], rootfs = a[2], tmp = a[3];
        new File(tmp).mkdirs();
        String home = "/home/prueba";
        List<String> argv = new ArrayList<>(List.of(proot, "--kill-on-exit", "--link2symlink", "-i", "1000:1000", "-r", rootfs, "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-w", home, "/usr/bin/env", "-i", "HOME=" + home, "TERM=xterm-256color", "LANG=C.UTF-8",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin", "GLIBC_TUNABLES=glibc.pthread.rseq=0", "USER=prueba", "LOGNAME=prueba", "/bin/bash", "-l"));
        List<String> env = List.of("PROOT_LOADER=" + loader, "PROOT_TMP_DIR=" + tmp, "PROOT_HOSTNAME=pixel-dev", "HOME=/root", "TERM=xterm-256color", "LANG=C.UTF-8", "PATH=/usr/bin:/bin");
        int[] r = TlPty.spawn(proot, argv.toArray(new String[0]), env.toArray(new String[0]), rootfs, 24, 80);   // como proot.start(cols = 80, rows = 24)
        int fd = r[0], pid = r[1];
        in = new FileInputStream(fdOf(fd)); out = new FileOutputStream(fdOf(fd));
        if (until("\\$ $", 60000) == null) { System.out.println("FAIL  no hay prompt"); System.exit(1); }
        send(" PS1='<<\\$>>'; stty -echoctl 2>/dev/null\n"); until("<<\\$>>", 5000);
        check("tamaño inicial (spawn rows=24, cols=80): stty size", run("stty size"), "24 80");
        check("tamaño inicial: tput cols", run("tput cols"), "80");
        TlPty.resize(fd, 31, 97);   // TlPty.resize(fd, rows, cols)
        check("tras resize(31 filas, 97 col): stty size", run("stty size"), "31 97");
        check("tras resize: tput cols", run("tput cols"), "97");
        check("tras resize: tput lines", run("tput lines"), "31");
        TlPty.resize(fd, 24, 41);   // ancho de móvil en vertical (p. ej.), filas distintas de columnas
        check("estrecho (24 filas, 41 col): stty size", run("stty size"), "24 41");
        // SIGWINCH: lo recibe el grupo de procesos en primer plano (aquí perl, que lee el tamaño dentro del manejador).
        send(" perl -e '$|=1; $SIG{WINCH}=sub{ my $s=`stty size`; chomp $s; print qq(GOT-WINCH=$s\\n) }; print qq(READY\\n); sleep 3'\n");
        until("READY", 10000); Thread.sleep(200);
        TlPty.resize(fd, 40, 120);
        String w = until("GOT-WINCH=\\d+ \\d+", 8000);
        check("el programa en primer plano recibe SIGWINCH y ve 40 120", w == null ? null : w.trim(), "GOT-WINCH=40 120");
        until("<<\\$>>", 8000);
        // ECHO: echoOn(fd) lee el flag del maestro. Un programa en primer plano lo apaga/enciende (como sudo al pedir la contraseña).
        send(" sh -c 'stty -echo; echo ECHO-OFF-SET; sleep 2; stty echo'\n");
        until("ECHO-OFF-SET", 10000); Thread.sleep(150);
        check("echoOn(fd) = 0 con el eco apagado por el programa", String.valueOf(TlPty.echoOn(fd)), "0");
        until("<<\\$>>", 8000); Thread.sleep(150);
        send(" sh -c 'stty -echo; stty echo; echo ECHO-ON-SET; sleep 2'\n");
        until("ECHO-ON-SET", 10000); Thread.sleep(150);
        check("echoOn(fd) = 1 con el eco encendido", String.valueOf(TlPty.echoOn(fd)), "1");
        until("<<\\$>>", 8000);
        System.out.println("INFO  echoOn(fd) = " + TlPty.echoOn(fd));
        send(" exit\n");
        int code = TlPty.waitFor(pid);
        System.out.println("INFO  waitFor = " + code);
        System.out.println(fails == 0 ? "== resultado: todo PASS" : "== resultado: " + fails + " FAIL");
        System.exit(fails == 0 ? 0 : 1);
    }
}
