//go:build unix

package tools

import (
	"os/exec"
	"syscall"
)

// startOwnGroup starts the program in a process group of its own, so the
// programs it starts can be stopped together with it.
func startOwnGroup(process *exec.Cmd) {
	process.SysProcAttr = &syscall.SysProcAttr{Setpgid: true}
}

// killTree stops a program and every program it started: its process group.
func killTree(process *exec.Cmd) error {
	return syscall.Kill(-process.Process.Pid, syscall.SIGKILL)
}
