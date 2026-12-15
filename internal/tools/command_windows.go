package tools

import (
	"os/exec"
	"strconv"
)

// startOwnGroup has nothing to do on Windows: taskkill finds the started
// programs by their parent.
func startOwnGroup(process *exec.Cmd) {}

// killTree stops a program and every program it started.
func killTree(process *exec.Cmd) error {
	taskkill := exec.Command("taskkill", "/T", "/F", "/PID", strconv.Itoa(process.Process.Pid))
	if err := taskkill.Run(); err != nil {
		return process.Process.Kill()
	}
	return nil
}
