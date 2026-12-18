/* SOLO PRUEBAS (native/tests/build-proot-x86-arm64emu.sh), nunca en la app.
 * Emula en x86_64 la forma de las syscalls de arm64 (ABI «generic»): las llamadas
 * antiguas del invitado se reescriben a su forma *at ANTES de que proot las vea,
 * igual que hace la glibc de aarch64 (rmdir -> unlinkat(AT_REMOVEDIR), etc.).  */
#include <fcntl.h>
extern void tl_emu_set_original(Tracee *tracee, Reg reg, word_t value);
/* Los registros de argumentos que vio el invitado: se le devuelven al salir (en x86_64 el núcleo
 * los conserva y la glibc cuenta con ello).  */
static struct { pid_t pid; word_t num, a[5]; } tl_emu_saved[512];
static void tl_emu_restore(Tracee *tracee)
{
    unsigned i = (unsigned) tracee->pid % 512;
    if (tl_emu_saved[i].pid != tracee->pid)
	return;
    tl_emu_saved[i].pid = 0;
    tl_emu_set_original(tracee, SYSARG_NUM, tl_emu_saved[i].num);
    tl_emu_set_original(tracee, SYSARG_1, tl_emu_saved[i].a[0]);
    tl_emu_set_original(tracee, SYSARG_2, tl_emu_saved[i].a[1]);
    tl_emu_set_original(tracee, SYSARG_3, tl_emu_saved[i].a[2]);
    tl_emu_set_original(tracee, SYSARG_4, tl_emu_saved[i].a[3]);
    tl_emu_set_original(tracee, SYSARG_5, tl_emu_saved[i].a[4]);
}
static void tl_emu_generic_abi(Tracee *tracee)
{
    unsigned slot = (unsigned) tracee->pid % 512;
    word_t num0 = peek_reg(tracee, CURRENT, SYSARG_NUM);
    word_t a4 = peek_reg(tracee, CURRENT, SYSARG_4), a5 = peek_reg(tracee, CURRENT, SYSARG_5);
    Sysnum before = get_sysnum(tracee, CURRENT);
    word_t a1 = peek_reg(tracee, CURRENT, SYSARG_1);
    word_t a2 = peek_reg(tracee, CURRENT, SYSARG_2);
    word_t a3 = peek_reg(tracee, CURRENT, SYSARG_3);
    const word_t cwd = (word_t) AT_FDCWD;
#define TL_SET(n, r1, r2, r3, r4, r5) do { set_sysnum(tracee, n); \
	poke_reg(tracee, SYSARG_1, r1); poke_reg(tracee, SYSARG_2, r2); poke_reg(tracee, SYSARG_3, r3); \
	poke_reg(tracee, SYSARG_4, r4); poke_reg(tracee, SYSARG_5, r5); } while (0)
    switch (get_sysnum(tracee, CURRENT)) {
    case PR_link:     TL_SET(PR_linkat, cwd, a1, cwd, a2, 0); break;
    case PR_unlink:   TL_SET(PR_unlinkat, cwd, a1, 0, 0, 0); break;
    case PR_rmdir:    TL_SET(PR_unlinkat, cwd, a1, AT_REMOVEDIR, 0, 0); break;
    case PR_rename:   TL_SET(PR_renameat, cwd, a1, cwd, a2, 0); break;
    case PR_symlink:  TL_SET(PR_symlinkat, a1, cwd, a2, 0, 0); break;
    case PR_readlink: TL_SET(PR_readlinkat, cwd, a1, a2, a3, 0); break;
    case PR_chmod:    TL_SET(PR_fchmodat, cwd, a1, a2, 0, 0); break;
    case PR_chown:    TL_SET(PR_fchownat, cwd, a1, a2, a3, 0); break;
    case PR_lchown:   TL_SET(PR_fchownat, cwd, a1, a2, a3, AT_SYMLINK_NOFOLLOW); break;
    case PR_mkdir:    TL_SET(PR_mkdirat, cwd, a1, a2, 0, 0); break;
    case PR_mknod:    TL_SET(PR_mknodat, cwd, a1, a2, a3, 0); break;
    case PR_access:   TL_SET(PR_faccessat, cwd, a1, a2, 0, 0); break;
    case PR_open:     TL_SET(PR_openat, cwd, a1, a2, a3, 0); break;
    case PR_creat:    TL_SET(PR_openat, cwd, a1, O_CREAT | O_WRONLY | O_TRUNC, a2, 0); break;
    case PR_stat:     TL_SET(PR_newfstatat, cwd, a1, a2, 0, 0); break;
    case PR_lstat:    TL_SET(PR_newfstatat, cwd, a1, a2, AT_SYMLINK_NOFOLLOW, 0); break;
    default: break;
    }
#undef TL_SET
    if (get_sysnum(tracee, CURRENT) != before) {
	tl_emu_saved[slot].pid = tracee->pid; tl_emu_saved[slot].num = num0;
	tl_emu_saved[slot].a[0] = a1; tl_emu_saved[slot].a[1] = a2; tl_emu_saved[slot].a[2] = a3;
	tl_emu_saved[slot].a[3] = a4; tl_emu_saved[slot].a[4] = a5;
    } else if (tl_emu_saved[slot].pid == tracee->pid)
	tl_emu_saved[slot].pid = 0;
}
