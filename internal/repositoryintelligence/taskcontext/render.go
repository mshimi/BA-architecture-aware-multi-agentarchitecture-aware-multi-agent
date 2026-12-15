package taskcontext

import (
	"fmt"
	"strings"
)

// Render writes the context as compact text for the agent's first message.
func (c TaskContext) Render() string {
	var text strings.Builder
	text.WriteString("Prepared by the Repository Intelligence from the analyzed repository")
	if c.SnapshotID != "" {
		text.WriteString(" (snapshot " + c.SnapshotID + ")")
	}
	text.WriteString(". It names the code the task is about; read the code yourself, and search further when something is missing.\n")

	if len(c.Types) == 0 {
		text.WriteString("\nNo types of the repository match the task's words.\n")
	} else {
		text.WriteString("\nTypes:\n")
		for _, item := range c.Types {
			fmt.Fprintf(&text, "- %s: %s\n", item.Name, item.Why)
			var place []string
			if item.Module != "" {
				place = append(place, "module "+item.Module)
			}
			if item.File != "" {
				place = append(place, item.File)
			}
			if len(place) > 0 {
				text.WriteString("  " + strings.Join(place, ", ") + "\n")
			}
			for _, method := range item.Methods {
				name := method.Name
				if method.Kind == "constructor" {
					name = "constructor"
				}
				signature := name + "(" + strings.Join(strings.Fields(method.Parameters), " ") + ")"
				if method.ReturnType != "" {
					signature += " " + method.ReturnType
				}
				fmt.Fprintf(&text, "  %s: lines %d-%d\n", signature, method.StartLine, method.EndLine)
			}
			if item.MoreMethods > 0 {
				fmt.Fprintf(&text, "  ... and %d more methods\n", item.MoreMethods)
			}
		}
	}

	if len(c.Modules) > 0 {
		text.WriteString("\nModules as they are now:\n")
		for _, module := range c.Modules {
			name := module.Name
			if module.BasePackage != "" {
				name += " (" + module.BasePackage + ")"
			}
			fmt.Fprintf(&text, "- %s: %s\n", name, module.Why)
			if !module.neighbor {
				fmt.Fprintf(&text, "  uses: %s; used by: %s\n", listOrNone(module.Uses), listOrNone(module.UsedBy))
			}
			fmt.Fprintf(&text, "  other modules can use now: %s\n", exposed(module))
		}
		if len(c.Violations) == 0 {
			text.WriteString("No broken architecture rules in these modules.\n")
		}
	}
	if len(c.Violations) > 0 {
		text.WriteString("\nBroken architecture rules in these modules:\n")
		for _, violation := range c.Violations {
			// A cycle has no single target; its message names the modules.
			if violation.Target == "" {
				fmt.Fprintf(&text, "- %s: %s: %s\n", violation.Kind, violation.Source, violation.Message)
				continue
			}
			fmt.Fprintf(&text, "- %s: %s → %s: %s\n", violation.Kind, violation.Source, violation.Target, violation.Message)
		}
	}

	if len(c.Tests) > 0 {
		text.WriteString("\nTests that reach this code, nearest first:\n")
		for _, test := range c.Tests {
			how := "reaches " + shortTarget(test.Reaches) + " directly"
			if test.Level > 1 {
				how = fmt.Sprintf("reaches %s, %d calls away", shortTarget(test.Reaches), test.Level)
			}
			if test.Via == "endpoint" {
				how += ", through " + test.Endpoint
			}
			fmt.Fprintf(&text, "- %s#%s: %s; %s:%d\n", test.Class, test.Method, how, test.File, test.StartLine)
		}
	}
	if c.Dropped > 0 {
		fmt.Fprintf(&text, "\n(%d more items did not fit; the repository tools find them.)\n", c.Dropped)
	}
	return text.String()
}

// shortTarget writes a target without its package:
// com.shop.order.OrderService.place → OrderService.place. An endpoint
// ("POST /api/orders") stays as it is.
func shortTarget(target string) string {
	if strings.Contains(target, " ") {
		return target
	}
	method := target[strings.LastIndex(target, ".")+1:]
	return simpleName(strings.TrimSuffix(target, "."+method)) + "." + method
}

// maxExposed is how many exposed types of a module the context lists; a
// large module exposes dozens.
const maxExposed = 10

// exposed lists the types a module exposes, relative to its base package:
// com.shop.cart.BookingFields → BookingFields.
func exposed(module Module) string {
	var names []string
	for i, name := range module.Exposes {
		if i == maxExposed {
			names = append(names, fmt.Sprintf("and %d more", len(module.Exposes)-maxExposed))
			break
		}
		if module.BasePackage != "" {
			name = strings.TrimPrefix(name, module.BasePackage+".")
		}
		names = append(names, name)
	}
	return listOrNone(names)
}

func listOrNone(list []string) string {
	if len(list) == 0 {
		return "none"
	}
	return strings.Join(list, ", ")
}
