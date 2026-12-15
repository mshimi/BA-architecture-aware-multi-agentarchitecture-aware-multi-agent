package repositoryintelligence

import (
	"errors"
)

// ErrUnsupportedProject is returned when no analyzer supports the project.
var ErrUnsupportedProject = errors.New("repositoryintelligence: no analyzer supports this project")

// Errors of the Query API.
var (
	ErrNotInitialized = errors.New("repositoryintelligence: call Initialize first")
	ErrNotSupported   = errors.New("repositoryintelligence: the project's technology does not support this question")
	ErrUnknownModule  = errors.New("repositoryintelligence: unknown module")
	ErrNotFound       = errors.New("repositoryintelligence: no method matches the target")
	ErrAmbiguous      = errors.New("repositoryintelligence: several methods match the target")
	ErrInvalidFilter  = errors.New("repositoryintelligence: invalid filter")
)
