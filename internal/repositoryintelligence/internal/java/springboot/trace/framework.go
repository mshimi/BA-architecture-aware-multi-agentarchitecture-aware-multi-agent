package trace

import (
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// frameworkCalls are annotations on a method that make Spring call it.
var frameworkCalls = map[string]bool{
	"Scheduled": true, "KafkaListener": true, "RabbitListener": true, "JmsListener": true, "SqsListener": true,
	"Bean": true, "PostConstruct": true, "PreDestroy": true, "ExceptionHandler": true, "InitBinder": true,
	"ModelAttribute": true,
}

// frameworkMethods are methods Spring calls on the classes that implement
// or extend these types.
var frameworkMethods = map[string][]string{
	"CommandLineRunner":    {"run"},
	"ApplicationRunner":    {"run"},
	"Filter":               {"doFilter"},
	"OncePerRequestFilter": {"doFilterInternal"},
	"GenericFilterBean":    {"doFilter"},
	"HandlerInterceptor":   {"preHandle", "postHandle", "afterCompletion"},
	"ApplicationListener":  {"onApplicationEvent"},
	"InitializingBean":     {"afterPropertiesSet"},
	"DisposableBean":       {"destroy"},
}

// frameworkReasons returns why the framework calls a method, e.g.
// "@Scheduled(cron = \"0 0 * * * *\")" or "CommandLineRunner.run". Endpoints
// and event listeners are not listed: their steps show them already.
func (t *Tracer) frameworkReasons(typeName, methodName string) []string {
	var reasons []string
	for _, method := range t.graph.MethodsNamed(typeName, methodName) {
		for _, annotation := range method.Annotations {
			name := lexical.LastPart(annotation.Name)
			if !frameworkCalls[name] {
				continue
			}
			reason := "@" + name
			if annotation.Arguments != "" {
				reason += "(" + annotation.Arguments + ")"
			}
			reasons = append(reasons, reason)
		}
	}
	// The library type may be above a project base class:
	// AuditFilter extends BaseFilter extends OncePerRequestFilter.
	for _, projectType := range t.graph.TypeAndSupertypes(typeName) {
		typ, _, _ := t.graph.Type(projectType)
		var supertypes []string
		supertypes = append(supertypes, typ.Extends...)
		supertypes = append(supertypes, typ.Implements...)
		for _, supertype := range supertypes {
			name := lexical.LastPart(supertype)
			for _, called := range frameworkMethods[name] {
				if called == methodName && t.graph.ResolveType(projectType, supertype) == "" {
					reasons = append(reasons, name+"."+methodName)
				}
			}
		}
	}
	return reasons
}
