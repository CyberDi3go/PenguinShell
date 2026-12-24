// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/** These values are shared by the installer, migration and ARM64 integration test. */
internal object MobilePackages {
    // The D-Bus session uses Android's actual UID. A terminal and its children
    // must use the guest's simulated IDs, especially during PAM authentication.
    val terminal = """
# PenguinShell Xfce. Only drop the exact desktop compatibility environment.
if [ "¤{LD_PRELOAD-}" = /usr/local/lib/ps-session.so:/usr/lib/aarch64-linux-gnu/libnss_wrapper.so:/usr/local/lib/ps-accept.so ]; then
    unset NSS_WRAPPER_PASSWD NSS_WRAPPER_GROUP
    # Sound and controllers also work for what is opened from here.
    export LD_PRELOAD=/usr/local/lib/ps-accept.so
    if [ -z "¤{BASH_EXECUTION_STRING+x}" ] && [ -t 0 ] && [ -t 1 ] && [ "¤#" -eq 0 ]; then
        if shopt -q login_shell; then exec /bin/bash -il; else exec /bin/bash -i; fi
    fi
fi
# The minimal image and upgraded homes do not always enable bash-completion.
# Keep Debian's completers for every grammar we don't recognize.
if [[ ¤- == *i* && -r /usr/share/bash-completion/bash_completion ]]; then
    if ! declare -F _comp_load >/dev/null; then
        . /usr/share/bash-completion/bash_completion
    fi
    for __ps_tool in apt apt-get sudo; do
        . "/usr/share/bash-completion/completions/¤__ps_tool"
    done
    unset __ps_tool
    __ps_names() {
        local file=/mnt/desk/packages-arm64.txt cache=¤HOME/.cache/penguinshell-names list temp
        local LC_ALL=C
        for list in /var/lib/apt/lists/*_binary-arm64_Packages*; do
            [[ -s ¤list ]] || continue
            if [[ ! -s ¤cache || -L ¤cache || /var/lib/apt/lists -nt ¤cache || ¤list -nt ¤cache ]]; then
                mkdir -p -- "¤HOME/.cache" || break
                temp=¤(mktemp "¤cache.XXXXXXXX") || break
                if apt-cache pkgnames >"¤temp" 2>/dev/null && [[ -s ¤temp ]]; then
                    mv -fT -- "¤temp" "¤cache" || { rm -f -- "¤temp"; break; }
                else
                    rm -f -- "¤temp"
                    break
                fi
            fi
            file=¤cache
            break
        done
        [[ -f ¤file && ! -L ¤file ]] || return 1
        # No shell expansion, command substitution or regexp from typed text.
        if [[ ¤file != "¤{__ps_file-}" || ¤1 != "¤{__ps_prefix-}" || -n "¤{temp-}" || -z ¤{__ps_hits[0]-} ]]; then
            mapfile -t __ps_hits < <(awk -v prefix="¤1" 'index(¤0,prefix)==1 && /^[a-z0-9][a-z0-9.+-]+¤/' "¤file")
            __ps_file=¤file
            __ps_prefix=¤1
        fi
        COMPREPLY=("¤{__ps_hits[@]}")
    }
    __ps_packages() {
        local offset=0 cur=¤{COMP_WORDS[COMP_CWORD]-}
        COMPREPLY=()
        [[ ¤{COMP_WORDS[0]} != sudo ]] || offset=1
        if [[ ¤{COMP_WORDS[offset]-} == @(apt|apt-get) && ¤{COMP_WORDS[offset+1]-} == @(install|reinstall|show|download) ]] &&
           ((COMP_CWORD >= offset+2)) && [[ ¤cur =~ ^[a-z0-9][a-z0-9.+-]*¤ ]] && __ps_names "¤cur"; then
            return 0
        fi
        case ¤{COMP_WORDS[0]} in
            sudo) _comp_cmd_sudo "¤@" ;;
            apt) _apt "¤@" ;;
            apt-get) _comp_cmd_apt_get "¤@" ;;
        esac
    }
    complete -F __ps_packages sudo apt apt-get
    bind 'set show-all-if-ambiguous on' 2>/dev/null || :
    bind 'set completion-query-items 60' 2>/dev/null || :
fi
""".trimStart().replace('¤', '$')

    // Debian's base image has no package indexes. Refresh only on an explicit
    // interactive install of a repository package. Keep sudo, apt-get, scripts,
    // simulation, local .deb files and all other invocations unchanged.
    val apt = """
#!/bin/sh
# PenguinShell mobile APT v1
if [ "¤{1-}" = install ] && [ "¤#" -gt 1 ] && [ -t 0 ] && [ "¤(/usr/bin/id -u)" = 0 ]; then
    refresh=no
    for arg do
        case "¤arg" in
            install) ;;
            -*|*/*|*.deb) refresh=no; break ;;
            *) refresh=yes ;;
        esac
    done
    if [ "¤refresh" = yes ]; then
        for list in /var/lib/apt/lists/*_binary-arm64_Packages*; do
            if [ -s "¤list" ]; then refresh=no; break; fi
        done
    fi
    if [ "¤refresh" = yes ]; then
        printf '%s\n' 'PenguinShell · Preparando el catálogo de Debian por primera vez…' >&2
        /usr/bin/apt-get -o Acquire::Languages=none -o APT::Update::Error-Mode=any update || {
            printf '%s\n' 'No se pudo actualizar el catálogo. Comprueba la red y prueba sudo apt update.' >&2
            exit 100
        }
    fi
fi
exec /usr/bin/apt "¤@"
""".trimStart().replace('¤', '$')

    fun install(bin: File) {
        val dest = File(bin, "apt")
        if (Files.exists(dest.toPath(), LinkOption.NOFOLLOW_LINKS)) return
        Bootstrap.writeAtomic(dest, apt, "rwxr-xr-x")
    }
}
