package springboot

import (
	"context"

	"multi_agent/internal/repositoryintelligence/internal/java/references"
	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Analyze reads the application, its endpoints and its type references.
func (a *Analyzer) Analyze(ctx context.Context, projectPath string) (model.Knowledge, error) {
	result, err := analyze(ctx, projectPath)
	if err != nil {
		return nil, err
	}
	return result, nil
}

// analyze runs all steps: application -> sources -> endpoints -> references.
func analyze(ctx context.Context, projectPath string) (knowledgeResult, error) {
	application, err := detect.Detect(projectPath)
	if err != nil {
		return knowledgeResult{}, err
	}

	if err := ctx.Err(); err != nil {
		return knowledgeResult{}, err
	}
	files, err := sources.Read(application.Java)
	if err != nil {
		return knowledgeResult{}, err
	}

	var warnings []string
	if detect.UsesSpringModulith(application.Java) {
		warnings = append(warnings, monolithWarning)
	}

	return knowledgeResult{
		Code:       NewCode(application, files),
		references: references.Find(files),
		warnings:   warnings,
	}, nil
}
