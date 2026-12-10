/*
 * Terminal Launcher (BUILD): réplica en Java de lo que el HOST hace antes de CADA arranque de proot,
 * para medir cuánto cuesta cada paso en una JVM. NO es el código de la app: copia, operación por operación,
 * L2sRepair.repair (camino limpio), LinuxMigration.beforeStart (camino con marca) y Bootstrap.apply
 * (full/.../linux/, -freeze + cambios de LÓGICA -nov-2026), más la variante "fast" propuesta.
 *
 * Uso: java BootstrapBench.java <rootfs> <carpeta-con-CA> <current|fast> <iteraciones>
 * Salida (stdout, CSV): modo,iteracion,paso,milisegundos
 * Ojo: es OpenJDK en x86_64 con ext4 en virtio, no ART en el móvil; la regex y el fsync son lo que más cambia.
 */
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;

public class BootstrapBench {
    static final LinkOption[] NOFOLLOW = {LinkOption.NOFOLLOW_LINKS};
    static final String[] ETC_BASES = {"passwd", "group", "shadow", "gshadow", "subuid", "subgid"};
    static final Pattern PEM = Pattern.compile("-----BEGIN CERTIFICATE-----[A-Za-z0-9+/=\\s]+-----END CERTIFICATE-----");
    static final Pattern DEBIAN_HTTP = Pattern.compile("http://(deb|security)\\.debian\\.org/");
    static final String RESOLV = "nameserver 9.9.9.9\nnameserver 1.1.1.1\n";
    static final String APT_CONF = "APT::Sandbox::User \"root\";\n";
    static final String POLICY = "#!/bin/sh\n# PenguinShell: no service starts on its own.\nexit 101\n";
    static final String PROFILE = "# PenguinShell: directorio actual (OSC 7) e historial al dia. Solo local.\nif [ -n \"$BASH_VERSION\" ]; then\n  __tl_prompt() { history -a; printf '\\033]7;file://localhost%s\\007' \"$PWD\"; }\n  HISTCONTROL=ignorespace\n  shopt -s histappend\n  case \";${PROMPT_COMMAND:-};\" in *\";__tl_prompt;\"*) ;; *) PROMPT_COMMAND=\"__tl_prompt${PROMPT_COMMAND:+;$PROMPT_COMMAND}\" ;; esac\nfi\n";
    static final String BEGIN = "# >>> PenguinShell >>>", END = "# <<< PenguinShell <<<";
    static boolean fast;
    static long fsyncs, writes, skipped;

    public static void main(String[] a) throws Exception {
        Path root = Paths.get(a[0]); Path ca = Paths.get(a[1]); fast = a[2].equals("fast"); int n = Integer.parseInt(a[3]);
        for (int i = 1; i <= n; i++) {
            fsyncs = writes = skipped = 0;
            long t0 = System.nanoTime();
            lap(a[2], i, "l2s_repair", () -> { if (fast) repairFast(root); else repair(root); });
            lap(a[2], i, "migration_stamp", () -> Files.readAttributes(root, BasicFileAttributes.class, NOFOLLOW).fileKey());
            lap(a[2], i, "bootstrap_resolv_profile_apt", () -> bootstrapSmall(root));
            lap(a[2], i, "bootstrap_hostname_hosts_bashrc", () -> writeHostname(root, "debian"));
            lap(a[2], i, "bootstrap_ca_bundle", () -> bootstrapCa(root, ca));
            lap(a[2], i, "bootstrap_sources_policy", () -> bootstrapSources(root));
            System.out.printf("%s,%d,TOTAL,%.3f%n", a[2], i, (System.nanoTime() - t0) / 1e6);
            System.out.printf("%s,%d,writes,%d%n%s,%d,fsyncs,%d%n%s,%d,skipped_writes,%d%n", a[2], i, writes, a[2], i, fsyncs, a[2], i, skipped);
        }
    }
    interface Op { void run() throws Exception; }
    static void lap(String mode, int i, String name, Op op) throws Exception {
        long t = System.nanoTime(); op.run();
        System.out.printf("%s,%d,%s,%.3f%n", mode, i, name, (System.nanoTime() - t) / 1e6);
    }

 // ---- Propuesta: camino rápido de L2sRepair. Marca = (inodo, mtime) de etc, var/lib/dpkg, status y status-old, guardada fuera del rootfs
 // (en la app: en las prefs, junto a la identidad del rootfs). Si coincide, solo se hacen 4 lstat; si no, repair() entero y se guarda la marca nueva.
    static String stamp(Path root) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String rel : new String[]{"etc", "var/lib/dpkg", "var/lib/dpkg/status", "var/lib/dpkg/status-old"}) {
            BasicFileAttributes at = Files.readAttributes(root.resolve(rel), BasicFileAttributes.class, NOFOLLOW);
            sb.append(at.fileKey()).append('/').append(at.lastModifiedTime().toMillis()).append('/').append(at.isSymbolicLink()).append(';');
        }
        return sb.toString();
    }
    static void repairFast(Path root) throws Exception {
        Path sf = Paths.get(System.getProperty("l2s.stamp", "/tmp/tl-bench/l2s.stamp"));
        String now = stamp(root);
        if (Files.isRegularFile(sf) && new String(Files.readAllBytes(sf), StandardCharsets.UTF_8).equals(now)) { skipped++; return; }
        repair(root);
        Files.write(sf, stamp(root).getBytes(StandardCharsets.UTF_8));
    }

 // ---- L2sRepair.repair, camino limpio (nada que reparar) ----
    static boolean isRealDir(Path p) { return Files.isDirectory(p, NOFOLLOW) && !Files.isSymbolicLink(p); }
    static boolean isRegular(Path p) { return Files.isRegularFile(p, NOFOLLOW) && !Files.isSymbolicLink(p); }
    static boolean absent(Path p) { return !Files.exists(p) && !Files.isSymbolicLink(p); }
    static boolean dangling(Path p) { return Files.isSymbolicLink(p) && !Files.exists(p); }
    static List<Path> list(Path d) throws IOException {
        try (DirectoryStream<Path> s = Files.newDirectoryStream(d)) {
            List<Path> l = new ArrayList<>(); s.forEach(l::add); l.sort(Comparator.comparing(p -> p.getFileName().toString())); return l;
        }
    }
    static void repair(Path root) throws Exception {
        Path v = root.resolve("var"); if (!isRealDir(v)) return;
        Path lib = v.resolve("lib"); if (!isRealDir(lib)) return;
        Path d = lib.resolve("dpkg"); if (!isRealDir(d)) return;
        Path etc = root.resolve("etc"); if (!isRealDir(etc)) return;
        for (String f : new String[]{"status", "status-old"}) if (dangling(d.resolve(f))) Files.deleteIfExists(d.resolve(f));
        Path status = d.resolve("status");
        if (!isRegular(status)) throw new IllegalStateException("fixture sin dpkg/status");
        Path old = d.resolve("status-old");
        if (isRegular(status) && absent(old)) throw new IllegalStateException("fixture sin status-old");
        for (Path p : list(d)) if (p.getFileName().toString().startsWith(".l2s.status") && dangling(p)) Files.deleteIfExists(p);
        List<Path> names = list(etc);
        for (String base : ETC_BASES) for (Path p : names) {
            String n = p.getFileName().toString();
            boolean m = n.equals(base + ".lock") || (n.length() > base.length() + 1 && n.startsWith(base + ".") && Character.isDigit(n.charAt(base.length() + 1)));
            if (m && Files.isSymbolicLink(p)) Files.deleteIfExists(p);
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            List<Path> all = list(etc);
            List<Path> l2s = all.stream().filter(p -> p.getFileName().toString().startsWith(".l2s.")).collect(Collectors.toList());
            List<Path> cand = all.stream().filter(p -> !p.getFileName().toString().startsWith(".")).collect(Collectors.toList());
            cand.addAll(l2s);
            for (Path l : l2s) {
                if (!Files.exists(l, NOFOLLOW) && !Files.isSymbolicLink(l)) continue;
                String name = l.getFileName().toString();
                boolean ref = false;
                for (Path o : cand) if (!o.equals(l) && Files.isSymbolicLink(o)) {
                    try { if (Files.readSymbolicLink(o).getFileName().toString().equals(name)) { ref = true; break; } } catch (Exception e) { }
                }
                if (!ref) { Files.deleteIfExists(l); changed = true; }
            }
        }
    }

 // ---- Bootstrap.apply ----
    static Path realDir(Path root, String rel) throws IOException {
        Path cur = root;
        for (String part : rel.split("/")) {
            cur = cur.resolve(part);
            if (Files.isSymbolicLink(cur)) throw new IOException("symlink " + rel);
            if (!Files.exists(cur, NOFOLLOW)) Files.createDirectory(cur);
            else if (!Files.isDirectory(cur, NOFOLLOW)) throw new IOException("not a dir " + rel);
        }
        return cur;
    }
    static boolean same(Path f, String text) {
        try { return fast && isRegular(f) && new String(Files.readAllBytes(f), StandardCharsets.UTF_8).equals(text); } catch (IOException e) { return false; }
    }
    static void writeReplacing(Path f, String text, String perms) throws IOException {
        if (same(f, text)) { skipped++; return; }
        Files.deleteIfExists(f);
        Files.write(f, text.getBytes(StandardCharsets.UTF_8)); writes++;
        Files.setPosixFilePermissions(f, PosixFilePermissions.fromString(perms));
    }
    static void writeAtomic(Path dest, String text, String perms) throws IOException {
        if (same(dest, text)) { skipped++; return; }
        Path parent = dest.getParent();
        Path tmp = parent.resolve("." + dest.getFileName() + ".tl-tmp");
        if (Files.exists(tmp, NOFOLLOW) || Files.isSymbolicLink(tmp)) Files.deleteIfExists(tmp);
        try (FileOutputStream o = new FileOutputStream(tmp.toFile())) { o.write(text.getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); fsyncs++; }
        writes++;
        Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString(perms));
        Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    static void bootstrapSmall(Path root) throws IOException {
        Path etc = realDir(root, "etc");
        writeReplacing(etc.resolve("resolv.conf"), RESOLV, "rw-------");
        writeReplacing(realDir(root, "etc/profile.d").resolve("tl-cwd.sh"), PROFILE, "rw-------");
        realDir(root, "root"); Path tmp = realDir(root, "tmp");
        File t = tmp.toFile(); t.setReadable(true); t.setWritable(true); t.setExecutable(true);
        realDir(root, "etc/apt/apt.conf.d");
    }
    static void writeHostname(Path root, String host) throws IOException {
        Path etc = realDir(root, "etc");
        for (String n : new String[]{"hostname", "hosts", "bash.bashrc"}) if (Files.isSymbolicLink(etc.resolve(n))) throw new IOException("symlink");
        writeAtomic(etc.resolve("hostname"), host + "\n", "rw-------");
        writeAtomic(etc.resolve("hosts"), "127.0.0.1 localhost\n127.0.1.1 " + host + "\n::1 localhost ip6-localhost ip6-loopback\n", "rw-------");
        Path rc = etc.resolve("bash.bashrc");
        String old = Files.isRegularFile(rc, NOFOLLOW) ? new String(Files.readAllBytes(rc), StandardCharsets.UTF_8) : "";
        int b = old.indexOf(BEGIN), e = old.indexOf(END);
        String base = (b >= 0 && e > b) ? old.substring(0, b) + old.substring(e + END.length()).replaceFirst("^\n+", "") : old;
        String block = BEGIN + "\nif [ -n \"$PS1\" ]; then PS1='\\u@" + host + ":\\w\\$ '; fi\nshopt -s histappend\ncase \":${HISTCONTROL-}:\" in *:ignorespace:*|*:ignoreboth:*) ;; *) HISTCONTROL=\"ignorespace${HISTCONTROL:+:$HISTCONTROL}\";; esac\n" + END + "\n";
        String neu = base.replaceAll("\n+$", "") + (base.isEmpty() ? "" : "\n") + block;
        writeAtomic(rc, neu, "rw-------");
    }
    static String caBundle(Path dir) throws IOException {
        File[] fs = dir.toFile().listFiles(File::isFile); if (fs == null) return "";
        Arrays.sort(fs, Comparator.comparing(File::getName));
        StringBuilder sb = new StringBuilder();
        for (File f : fs) { Matcher m = PEM.matcher(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); while (m.find()) sb.append(m.group()).append('\n'); }
        return sb.toString();
    }
    static void bootstrapCa(Path root, Path caDir) throws IOException {
        Path certs = realDir(root, "etc/ssl/certs");
        Path out = certs.resolve("tl-android-ca.pem");
        if (fast) {
 // Propuesta: marca = nombre+tamaño+mtime de cada fichero de la carpeta de CA; si coincide con la guardada y el bundle existe, no se lee ni se escribe nada.
            StringBuilder st = new StringBuilder();
            File[] fs = caDir.toFile().listFiles(File::isFile); Arrays.sort(fs, Comparator.comparing(File::getName));
            for (File f : fs) st.append(f.getName()).append(':').append(f.length()).append(':').append(f.lastModified()).append('\n');
            Path stamp = certs.resolve(".tl-android-ca.stamp");
            String prev = isRegular(stamp) ? new String(Files.readAllBytes(stamp), StandardCharsets.UTF_8) : "";
            if (prev.equals(st.toString()) && isRegular(out) && Files.size(out) > 0) { skipped++; return; }
            String ca = caBundle(caDir);
            if (!ca.isEmpty()) { writeReplacing(out, ca, "rw-------"); Files.write(stamp, st.toString().getBytes(StandardCharsets.UTF_8)); }
            return;
        }
        String ca = caBundle(caDir);
        if (!ca.isEmpty()) writeReplacing(out, ca, "rw-------");
    }
    static void bootstrapSources(Path root) throws IOException {
        Path apt = realDir(root, "etc/apt/apt.conf.d");
        Path debianCa = root.resolve("etc/ssl/certs/ca-certificates.crt");
        boolean has = isRegular(debianCa) && Files.size(debianCa) > 0;
        writeReplacing(apt.resolve("99terminal-launcher"), APT_CONF + "Acquire::https::CaInfo \"" + (has ? "/etc/ssl/certs/ca-certificates.crt" : "/etc/ssl/certs/tl-android-ca.pem") + "\";\n", "rw-------");
        for (String rel : new String[]{"etc/apt/sources.list.d/debian.sources", "etc/apt/sources.list.d/ubuntu.sources", "etc/apt/sources.list"}) {
            Path f = root.resolve(rel);
            if (!isRegular(f)) continue;
            String old = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
            String neu = DEBIAN_HTTP.matcher(old).replaceAll("https://deb.debian.org/");
            if (!neu.equals(old)) { writeReplacing(f, neu, "rw-------"); }
        }
        Path policy = realDir(root, "usr/sbin").resolve("policy-rc.d");
        writeReplacing(policy, POLICY, "rwx------");
    }
}
