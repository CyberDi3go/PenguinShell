/* Prueba en x86_64: instala un filtro seccomp que responde SIGSYS (SECCOMP_RET_TRAP) a
 * setuid/setresuid/... como hace el filtro de zygote de Android, y ejecuta la orden dada. */
#include <stddef.h>
#include <stdio.h>
#include <unistd.h>
#include <sys/prctl.h>
#include <sys/syscall.h>
#include <linux/audit.h>
#include <linux/filter.h>
#include <linux/seccomp.h>
#define A(n) BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, n, 0, 1), BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_TRAP)
int main(int argc, char **argv)
{
    struct sock_filter f[] = {
	BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, arch)),
	BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, AUDIT_ARCH_X86_64, 1, 0),
	BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ALLOW),
	BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, nr)),
	A(__NR_setuid), A(__NR_setgid), A(__NR_setreuid), A(__NR_setregid), A(__NR_setresuid),
	A(__NR_setresgid), A(__NR_setfsuid), A(__NR_setfsgid), A(__NR_setgroups),
	BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ALLOW),
    };
    struct sock_fprog p = { sizeof(f) / sizeof(f[0]), f };
    if (argc < 2) return 2;
    if (prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0) || prctl(PR_SET_SECCOMP, SECCOMP_MODE_FILTER, &p)) { perror("seccomp"); return 1; }
    execvp(argv[1], argv + 1); perror("exec"); return 127;
}
