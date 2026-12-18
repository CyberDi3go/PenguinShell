package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Base64

/** completion programable con la línea entera (`__tl_k l`) contra bash real, con funciones y apt-cache de mentira. */
class R14TabTest {
    private val bash = listOf("/bin/bash", "/usr/bin/bash").map(::File).firstOrNull { it.canExecute() }

 /** Ejecuta `__tl_k l <línea en base64>` en un bash con las FUNCTIONS reales y devuelve (candidatos, volcado de COMP_*). */
    private fun query(line: String, prelude: String = "", fakeBin: File? = null, kind: Char = 'l'): List<String> {
        assumeTrue("sin bash", bash != null)
        File("build").takeIf { it.isDirectory }?.let { File(it, "tab-functions.sh").writeText(ShellScripts.FUNCTIONS) }
        val b64 = Base64.getEncoder().encodeToString(line.toByteArray())
        val script = "set +o history; ${ShellScripts.FUNCTIONS}\n__tl_n=n\n$prelude\n__tl_k $kind '$b64'\n"
        val pb = ProcessBuilder(bash!!.path, "--norc", "--noprofile", "-c", script).redirectErrorStream(false)
        pb.environment()["PATH"] = (fakeBin?.path?.plus(":") ?: "") + "/usr/bin:/bin"
        pb.environment()["HOME"] = "/nonexistent"
        pb.directory(fakeBin ?: File("."))
        val p = pb.start(); p.outputStream.close()
        val out = p.inputStream.readBytes().toString(Charsets.ISO_8859_1); p.waitFor()
        val m = Regex("\u001b]6973;n;c;([A-Za-z0-9+/=]*)\u0007").find(out) ?: return listOf("<<sin marca>>")
        if (m.groupValues[1].isEmpty()) return emptyList()
        return String(Base64.getDecoder().decode(m.groupValues[1]), Charsets.UTF_8).split('\u0000').filter { it.isNotEmpty() }
    }

    private val fn = "_dump() { COMPREPLY=(\"W=\${#COMP_WORDS[@]}\" \"C=\$COMP_CWORD\" \"L=\$COMP_LINE\" \"P=\$COMP_POINT\" \"cur=\$2\" \"prev=\$3\"); }; complete -F _dump dumpcmd;\n"

    @Test fun compWordsCwordLineAndPointFromTheWholeLine() {
        assertEquals(listOf("W=4", "C=3", "L=dumpcmd a -x b", "P=14", "cur=b", "prev=-x"), query("dumpcmd a -x b", fn))
 // espacio final = palabra vacía; varios espacios se colapsan en COMP_WORDS pero COMP_LINE queda tal cual
        assertEquals(listOf("W=3", "C=2", "L=dumpcmd  a", "P=11", "cur=", "prev=a"), query("dumpcmd  a ", fn))
    }

    @Test fun registeredFunctionWithNoMatchesDoesNotFallBackToFiles() {
        val d = File("build/tab14").absoluteFile; d.mkdirs(); File(d, "zzzfile").writeText("x")
        val none = "_none() { COMPREPLY=(); }; complete -F _none nonecmd;\n"
        assertEquals(emptyList<String>(), query("nonecmd zzz", none, d))
 // sin función registrada sí se completan ficheros, como bash con `-o default`
        assertEquals(listOf("zzzfile"), query("plaincmd zzz", "", d))
    }

    @Test fun aptFallbackUsesAptCacheForInstallRemoveShowAndSudo() {
        val d = File("build/tab14bin").absoluteFile; d.mkdirs()
        val ac = File(d, "apt-cache")
        ac.writeText("#!/bin/sh\n# --no-generate pkgnames <prefijo>\n[ \"\$1\" = --no-generate ] && [ \"\$2\" = pkgnames ] || exit 2\nfor p in python3 python3-pip pyth-x firefox git; do case \"\$p\" in \"\$3\"*) echo \"\$p\";; esac; done\n")
        ac.setExecutable(true)
        assertEquals(listOf("python3", "python3-pip"), query("apt install python3", "", d).sorted().take(2))
        assertEquals(listOf("pyth-x", "python3", "python3-pip"), query("sudo apt install pyth", "", d).sorted())
 // con bash-completion del anfitrión, `remove` completa los INSTALADOS (como bash de escritorio); aquí solo hay que ver que sale algo
        assertTrue(query("sudo apt-get remove fi", "", d).isNotEmpty())
        assertTrue("firefox" in query("sudo apt-get install fi", "", d))
        assertEquals(listOf("git"), query("apt show gi", "", d))
        assertEquals(emptyList<String>(), query("apt install zzzz", "", d))
 // opciones y subórdenes sin paquetes no usan apt-cache
        assertEquals(emptyList<String>(), query("apt update fi", "", d).filter { it == "firefox" })
        assertEquals(emptyList<String>(), query("apt install -", "", d).filter { it == "firefox" })
    }

    @Test fun listIsCappedWithTruncatedMarker() {
        val many = "_many() { COMPREPLY=(); local i; for i in \$(seq 1 450); do COMPREPLY+=(\"item\$i\"); done; }; complete -F _many manycmd;\n"
        val r = query("manycmd it", many)
        assertTrue(r.last() == "\u0001")
        assertEquals(200, r.size) // 199 + marca
    }

    @Test fun unsafeLinesAreNeverEvaluated() {
        val d = File("build/tab14inj").absoluteFile; d.mkdirs(); File(d, "pwned").delete()
        for (l in listOf("dumpcmd \$(touch pwned)", "dumpcmd `touch pwned`", "dumpcmd a;touch pwned", "dumpcmd 'x", "dumpcmd a|b", "dumpcmd a\nb")) {
            assertEquals(l, emptyList<String>(), query(l, fn, d))
        }
        assertFalse(File(d, "pwned").exists())
    }

    @Test fun lineKindIsAcceptedByKeyQueryButNothingElse() {
        val q = ShellScripts.keyQuery('l', "YQ==")
        assertTrue(q.endsWith("; __tl_k l 'YQ=='\n") && q.length < 3500 && q.count { it == '\n' } == 1)
 // la línea de arranque no crece más de lo que cabe en un write al tty (4096)
        assertTrue(ShellScripts.init(org.nivoshell.penguinshell.core.Nonce.create(), null).size < 3800)
        runCatching { ShellScripts.keyQuery('x', "YQ==") }.let { assertTrue(it.isFailure) }
        runCatching { ShellScripts.keyQuery('l', "a;b") }.let { assertTrue(it.isFailure) }
    }

 /** Rootfs de Docker/proot: sin pkgcache.bin, `--no-generate` falla; entonces se usa apt-cache sin esa opción. */
    @Test fun aptFallbackWorksWhenNoGenerateFails() {
        val d = File("build/tab14nogen").absoluteFile; d.mkdirs()
        val ac = File(d, "apt-cache")
        ac.writeText("#!/bin/sh\n[ \"\$1\" = --no-generate ] && { echo 'E: Could not open file  - open' >&2; exit 100; }\n[ \"\$1\" = pkgnames ] || exit 2\nfor p in python3 python3-pip git; do case \"\$p\" in \"\$2\"*) echo \"\$p\";; esac; done\n")
        ac.setExecutable(true)
        // Se fuerza que la función registrada no encuentre nada, independientemente de
        // qué versión de bash-completion tenga el equipo que ejecuta la prueba.
        val prelude = "_comp_load() { return 1; }; _blank() { COMPREPLY=(''); }; complete -F _blank sudo;"
        assertEquals(listOf("python3", "python3-pip"), query("sudo apt install pyth", prelude, d).sorted())
    }

 /** git y otras funciones con `-o nospace` devuelven «checkout » con espacio final: no debe llegar a la línea. */
    @Test fun trailingSpacesOfCandidatesAreStripped() {
        val p = "_sp() { COMPREPLY=(\"checkout \" \"cherry-pick \" \"  \"); }; complete -o nospace -F _sp spcmd;\n"
        assertEquals(listOf("checkout", "cherry-pick"), query("spcmd che", p))
    }
}
