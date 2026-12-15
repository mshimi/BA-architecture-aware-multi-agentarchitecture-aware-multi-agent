package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/trace"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Trace follows a method the given number of levels up and down.
func (c *Code) Trace(method model.MethodRef, callers, callees int) model.Trace {
	trace := c.tracerOnce().Trace(method.Type, method.Method, trace.Options{Callers: callers, Callees: callees})
	return model.Trace{
		Start:   toModelStep(trace.Start),
		Callers: toModelSteps(trace.Callers),
		Callees: toModelSteps(trace.Callees),
	}
}

func toModelSteps(steps []trace.Step) []model.Step {
	var result []model.Step
	for _, step := range steps {
		result = append(result, toModelStep(step))
	}
	return result
}

func toModelStep(step trace.Step) model.Step {
	return model.Step{
		Level:     step.Level,
		Kind:      step.Kind,
		Type:      step.Type,
		Name:      step.Name,
		CallLine:  step.CallLine,
		Through:   step.Through,
		Endpoint:  step.Endpoint,
		File:      step.File,
		StartLine: step.StartLine,
		EndLine:   step.EndLine,
	}
}
