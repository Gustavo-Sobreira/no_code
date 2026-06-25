# 02 — Message Contracts

## General rules

All JADE messages must:

1. use explicit ontology names;
2. contain JSON payloads;
3. include `run_id`;
4. include `source_agent` and `target_agent` when possible;
5. preserve backward compatibility with existing request payloads at the UI boundary.

## Ontology list

```text
START_PIPELINE
GIT_REPOSITORY_READY
GIT_REPOSITORY_FAILED
START_GIT_STRATEGY
GIT_STRATEGY_DONE
GIT_STRATEGY_FAILED
REPOS_READY
REPOS_FAILED
START_CODE_ANALYSIS
CODE_ANALYSIS_DONE
CODE_ANALYSIS_FAILED
START_COMPARISON
COMPARISON_DONE
COMPARISON_FAILED
START_SENIOR_RISK_ANALYSIS
SENIOR_RISK_DONE
SENIOR_RISK_FAILED
START_SENIOR_CODE_ANALYSIS
SENIOR_CODE_DONE
SENIOR_CODE_FAILED
START_LLM_SYNTHESIS
LLM_REPORT_DONE
LLM_REPORT_FAILED
PIPELINE_DONE
PIPELINE_FAILED
```

## UI -> CoordinatorAgent

Endpoint may preserve existing format.

Normalized internal payload:

```json
{
  "run_id": "uuid",
  "repository_url": "https://github.com/owner/project.git",
  "analysis_window": {
    "type": "versions",
    "value": 3,
    "version_preference": "major"
  },
  "granularity": "version",
  "selected_metrics": ["bugs", "vulnerabilities", "security_hotspots"]
}
```

## CoordinatorAgent -> GitAgent

Ontology:

```text
START_PIPELINE
```

Payload:

```json
{
  "run_id": "uuid",
  "repository_url": "https://github.com/owner/project.git",
  "versioning_strategy": "major",
  "version_count": 3,
  "granularity": "version",
  "selected_metrics": ["bugs", "vulnerabilities"],
  "created_at": "2026-06-24T15:30:22Z"
}
```

## GitAgent -> CoordinatorAgent

Success ontology:

```text
GIT_REPOSITORY_READY
```

Failure ontology:

```text
GIT_REPOSITORY_FAILED
```

Payload:

```json
{
  "run_id": "uuid",
  "repository_url": "https://github.com/owner/project.git",
  "repository_path": "/data/git-repositories/owner_project",
  "versioning_strategy": "major",
  "version_count": 3,
  "granularity": "version",
  "storage_action": "clone|fetch",
  "ok": true,
  "reason": "..."
}
```

## CoordinatorAgent -> GitStrategistAgent

Ontology:

```text
START_GIT_STRATEGY
```

Payload:

```json
{
  "run_id": "uuid",
  "repository_url": "https://github.com/owner/project.git",
  "repository_path": "/data/git-repositories/owner_project",
  "versioning_strategy": "major",
  "version_count": 3,
  "granularity": "version",
  "max_commits_per_minor": 30
}
```

## GitStrategistAgent -> CoordinatorAgent

Success ontology:

```text
REPOS_READY
```

Failure ontology:

```text
REPOS_FAILED
```

Payload:

```json
{
  "run_id": "uuid",
  "repository_path": "/data/git-repositories/owner_project",
  "versioning_strategy": "major",
  "version_count": 3,
  "granularity": "version",
  "temporary_repositories": [
    {
      "temporary_repository_id": "...",
      "temporary_repository_path": "/data/repos_temp/20260624153022_e11e8bb_v3.0.1",
      "version": "v3.0.1",
      "commit_sha": "e11e8bb9211b126adf528f3c0c24ad7dbc6eaffa",
      "short_sha": "e11e8bb",
      "author_date": "2026-06-24T15:20:00Z",
      "committer_date": "2026-06-24T15:30:22Z",
      "changed_files": ["src/main.js", "README.md"]
    }
  ]
}
```

## CoordinatorAgent -> CodeAnalyzerAgent

Ontology:

```text
START_CODE_ANALYSIS
```

Payload:

```json
{
  "run_id": "uuid",
  "temporary_repositories": [
    {
      "temporary_repository_id": "...",
      "temporary_repository_path": "/data/repos_temp/20260624153022_e11e8bb_v3.0.1",
      "version": "v3.0.1",
      "commit_sha": "e11e8bb9211b126adf528f3c0c24ad7dbc6eaffa"
    }
  ],
  "selected_metrics": ["bugs", "vulnerabilities", "security_hotspots"]
}
```

## CodeAnalyzerAgent -> CoordinatorAgent

Success ontology:

```text
CODE_ANALYSIS_DONE
```

Failure ontology:

```text
CODE_ANALYSIS_FAILED
```

Payload:

```json
{
  "run_id": "uuid",
  "analyzed_repositories": 3,
  "failed_repositories": 0,
  "result_collection": "code_analysis_results"
}
```

## CoordinatorAgent -> ComparatorAgent

Ontology:

```text
START_COMPARISON
```

Payload:

```json
{
  "run_id": "uuid",
  "ordering": "oldest_to_newest",
  "metric_directions": {
    "bugs": "lower_is_better",
    "vulnerabilities": "lower_is_better",
    "security_hotspots": "lower_is_better",
    "code_smells": "lower_is_better",
    "complexity": "lower_is_better",
    "coverage": "higher_is_better",
    "tests.successes": "higher_is_better",
    "tests.errors": "lower_is_better"
  }
}
```

## ComparatorAgent -> CoordinatorAgent

Success ontology:

```text
COMPARISON_DONE
```

Failure ontology:

```text
COMPARISON_FAILED
```

Payload:

```json
{
  "run_id": "uuid",
  "comparison_count": 2,
  "result_collection": "comparison_results"
}
```

## CoordinatorAgent -> SeniorRiskAgent

Ontology:

```text
START_SENIOR_RISK_ANALYSIS
```

Payload:

```json
{
  "run_id": "uuid",
  "input_collections": ["code_analysis_results", "comparison_results"]
}
```

## CoordinatorAgent -> SeniorCodeAgent

Ontology:

```text
START_SENIOR_CODE_ANALYSIS
```

Payload:

```json
{
  "run_id": "uuid",
  "input_collections": ["code_analysis_results", "comparison_results", "temporary_repositories"]
}
```

## Senior agents -> CoordinatorAgent

Ontologies:

```text
SENIOR_RISK_DONE
SENIOR_RISK_FAILED
SENIOR_CODE_DONE
SENIOR_CODE_FAILED
```

Payload:

```json
{
  "run_id": "uuid",
  "assessment_type": "risk|code",
  "result_collection": "senior_assessments"
}
```

## CoordinatorAgent -> LLMAgent

Ontology:

```text
START_LLM_SYNTHESIS
```

Payload:

```json
{
  "run_id": "uuid",
  "required_inputs": [
    "code_analysis_results",
    "comparison_results",
    "senior_assessments"
  ]
}
```

## LLMAgent -> CoordinatorAgent

Success ontology:

```text
LLM_REPORT_DONE
```

Failure ontology:

```text
LLM_REPORT_FAILED
```

Payload:

```json
{
  "run_id": "uuid",
  "result_collection": "llm_reports",
  "finalized": true
}
```
