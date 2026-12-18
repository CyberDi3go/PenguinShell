#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Fresh Linux PTY samples for R7CaptureReplayTest, separate from historical data."""

import argparse
import os
from pathlib import Path
import pty
import select
import tempfile
import termios
import time

# ReplayStack substitutes its own session ID for the 16-hex fixture placeholder.
# Bash emits a fixed, synthetic home ("/home/prueba"), never the host directory.
MARK = b"\x1b]6973;0000000000000000;p;"
ON = b"\x1b[?2004h"
OFF = b"\x1b[?2004l\r"
PROMPT = r"""printf '\033]6973;0000000000000000;p;%s;L2hvbWUvcHJ1ZWJh\007' "$?" """
LONG = b"0123456789" * 12
# Name, command, expected exit code, expected stdout/stderr fragment, prior input.
CASES = [
    ("ls", b"ls", 0, b"notas.txt", b""),
    ("false", b"false", 1, b"", b""),
    ("cd-noexiste", b"cd noexiste", 1, b"noexiste", b""),
    ("grok", b"grok", 127, b"grok: command not found", b""),
    ("echo-ls", b"echo ls", 0, b"ls", b""),
    ("ls-noexiste", b"ls noexiste", 2, b"noexiste", b""),
    ("larga", b"echo " + LONG, 0, LONG, b""),
    ("previo-flecha-ctrlU-luego-grok", b"grok", 127, b"grok: command not found", b"\x1b[A\x15"),
    ("previo-flecha-ctrlAK-luego-grok", b"grok", 127, b"grok: command not found", b"\x1b[A\x01\x0b"),
    ("previo-tab-luego-grok", b"grok", 127, b"grok: command not found", b"\t"),
]


def read_prompt(fd, status):
    """Collect the PTY stream up to and including Bash's full next prompt."""
    suffix = MARK + str(status).encode() + b";L2hvbWUvcHJ1ZWJh\x07" + ON
    data = bytearray()
    deadline = time.monotonic() + 5
    while not data.endswith(ON):
        timeout = max(0, deadline - time.monotonic())
        if not select.select([fd], [], [], timeout)[0]:
            raise TimeoutError("Readline did not display the next prompt")
        part = os.read(fd, 8192)
        if not part or len(data) > 16384:
            raise RuntimeError("Unexpected PTY stream")
        data.extend(part)
    if not data.endswith(suffix) or data.count(MARK) != 1:
        raise RuntimeError("Unexpected exit status or terminal marker")
    return bytes(data)


def enter(fd, command, mode):
    if mode == "appnl":
        os.write(fd, command + b"\n")
    else:
        if mode == "char":
            for byte in command:
                os.write(fd, bytes([byte]))
                time.sleep(.004)
        else:
            os.write(fd, command)
            time.sleep(.02)
        os.write(fd, b"\r")


def capture(home, out, cols, rows):
    pid, fd = pty.fork()
    if pid == 0:
        os.chdir(home)
        termios.tcsetwinsize(0, (rows, cols))
        # Only ls exists on this PATH, even if a host program is named "grok".
        os.execve("/bin/bash", ["bash", "--noprofile", "--norc", "-i"], {
            "TERM": "xterm-256color", "LC_ALL": "C", "PATH": str(home / ".bin"),
            "HOME": str(home), "HISTFILE": "/dev/null", "INPUTRC": str(home / ".inputrc"),
            "PS1": "", "PS2": "", "PROMPT_COMMAND": PROMPT,
        })
    try:
        read_prompt(fd, 0)
        for mode in ("char", "linea", "appnl"):
            for name, command, status, expected, prior in CASES:
                if prior.startswith(b"\x1b[A"):
                    # Recall a real entry from this shell's temporary in-memory history.
                    enter(fd, b"ls", "appnl")
                    read_prompt(fd, 0)
                if prior:
                    os.write(fd, prior)
                    time.sleep(.02)
                enter(fd, command, mode)
                raw = read_prompt(fd, status)
                echo, sep, rest = raw.partition(OFF)
                body = rest.partition(MARK)[0]
                if not sep or not echo.endswith(b"\r\n") or str(home).encode() in raw:
                    raise RuntimeError(f"Unexpected terminal framing in {name}")
                if status == 0 or name == "false":
                    valid = body == (expected + b"\r\n" if expected else b"")
                else:
                    valid = expected in body and body.endswith(b"\r\n")
                if not valid:
                    raise RuntimeError(f"Unexpected output in {name}")
                stem = out / f"{name}-{cols}x{rows}-{mode}"
                stem.with_suffix(".bin").write_bytes(raw)
                stem.with_suffix(".txt").write_text(
                    f"Nueva captura PTY de Bash «{command.decode()}»\n"
                    f"{cols}x{rows} / {mode} / estado {status}\n", encoding="utf-8")
        os.write(fd, b"exit 0\r")
        while select.select([fd], [], [], 3)[0]:
            try:
                if not os.read(fd, 8192):
                    break
            except OSError:
                break
    finally:
        os.close(fd)
        _, status = os.waitpid(pid, 0)
    if status:
        raise RuntimeError("Bash exited unexpectedly")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="New directory for TL_PTY_CAPTURAS")
    out = parser.parse_args().output
    if os.geteuid() == 0:
        parser.error("Run under a regular user account")
    if out.exists():
        parser.error("Use a new directory to avoid mixing or overwriting recordings")
    with tempfile.TemporaryDirectory() as tmp:
        home = Path(tmp)
        (home / "notas.txt").touch()
        (home / ".bin").mkdir()
        (home / ".bin/ls").symlink_to("/bin/ls")
        (home / ".inputrc").write_text("set enable-bracketed-paste on\nset editing-mode emacs\n")
        staging = home / ".results"
        staging.mkdir()
        for cols, rows in [(40, 20), (97, 31)]:
            capture(home, staging, cols, rows)
        import shutil
        shutil.copytree(staging, out)
    print(f"PASS {len(CASES) * 6} fresh interactive Bash PTY captures")


if __name__ == "__main__":
    main()
