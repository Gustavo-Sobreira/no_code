# 03 — Persistence Contracts

## General rules

1. Use MongoDB.
2. Use English field names.
3. Use `snake_case`.
4. Always include `run_id`.
5. Always include `created_at`.
6. Include `updated_at` when a document can change.
7. Persist agent logs in `agent_logs`.
8. Do not store unsupported LLM claims as facts.

## Collections

Required collections:

```text
pipeline_runs
git_repositories
version_selections
temporary_repositories
code_analysis_results
comparison_results
senior_assessments
llm_reports
agent_logs
```

## pipeline_runs

Purpose: global execution status controlled by `CoordinatorAgent`.

```json
{
  "run_id": "uuid",
  "repository_url": "https://github.com/owner/project.git",
  "current_stage": "GIT|STRATEGY|CODE_ANALYSIS|COMPARISON|SENIOR_RISK|SENIOR_CODE|LLM|DONE|FAILED",
  "granularity": "version|commit",
  "versioning_strategy": "major|minor",
  "version_count": 3,
  "selected_metrics": ["bugs", "vulnerabilities"],
  "agent_status": {
    "git_agent": "pending|running|done|failed",
    "git_strategist_agent": "pending|running|done|failed",
    "code_analyzer_agent": "pending|running|done|failed",
    "comparator_agent": "pending|running|done|failed",
    "senior_risk_agent": "pending|running|done|failed",
    "senior_code_agent": "pending|running|done|failed",
    "llm_agent": "pending|running|done|failed"
  },
  "failed": false,
  "failure_reason": null,
  "created_at": "2026-06-24T15:30:22Z",
  "updated_at": "2026-06-24T15:30:22Z",
  "finished_at": null
}
```

## git_repositories

Purpose: persistent repository clone/fetch metadata.

```json
{
  "run_id": "uuid",
  "repository_url": "https://github.com/owner/project.git",
  "repository_path": "/data/git-repositories/owner_project",
  "storage_action": "clone|fetch",
  "default_branch": "main",
  "head_commit_sha": "...",
  "created_at": "...",
  "updated_at": "..."
}
```

## version_selections

Purpose: selected versions/commits from Git tags.

```json
{
  "run_id": "uuid",
  "repository_path": "/data/git-repositories/owner_project",
  "source": "git_tags",
  "versioning_strategy": "major",
  "version_count": 3,
  "granularity": "version",
  "max_commits_per_minor": 30,
  "truncated": false,
  "selected_versions": [
    {
      "version": "v3.0.1",
      "normalized_version": "3.0.1",
      "commit_sha": "e11e8bb9211b126adf528f3c0c24ad7dbc6eaffa",
      "short_sha": "e11e8bb",
      "author_date": "...",
      "committer_date": "..."
    }
  ],
  "created_at": "..."
}
```

## temporary_repositories

Purpose: temporary repositories containing only modified files.

```json
{
  "run_id": "uuid",
  "temporary_repository_id": "uuid",
  "temporary_repository_path": "/data/repos_temp/20260624153022_e11e8bb_v3.0.1",
  "repository_url": "https://github.com/owner/project.git",
  "base_repository_path": "/data/git-repositories/owner_project",
  "version": "v3.0.1",
  "commit_sha": "e11e8bb9211b126adf528f3c0c24ad7dbc6eaffa",
  "short_sha": "e11e8bb",
  "author_date": "...",
  "committer_date": "...",
  "changed_files": ["src/main.js", "README.md"],
  "metadata_file": "/data/repos_temp/20260624153022_e11e8bb_v3.0.1/repo_metadata.json",
  "created_at": "..."
}
```

## repo_metadata.json

Each temporary repository must include:

```json
{
  "run_id": "uuid",
  "repository_url": "https://github.com/owner/project.git",
  "version": "v3.0.1",
  "commit_sha": "e11e8bb9211b126adf528f3c0c24ad7dbc6eaffa",
  "short_sha": "e11e8bb",
  "author_name": "Name",
  "author_email": "email@example.com",
  "author_date": "...",
  "committer_date": "...",
  "branch": "main",
  "changed_files": ["src/main.js", "README.md"]
}
```

## code_analysis_results

Purpose: SonarQube and test results per temporary repository.

```json
{
  "run_id": "uuid",
  "temporary_repository_id": "uuid",
  "commit_sha": "e11e8bb9211b126adf528f3c0c24ad7dbc6eaffa",
  "commit_date": "2026-06-24T15:30:22Z",
  "version": "v3.0.1",
  "temporary_repository_path": "/data/repos_temp/20260624153022_e11e8bb_v3.0.1",
  "sonarqube": {
    "bugs": 0,
    "vulnerabilities": 0,
    "security_hotspots": 0,
    "code_smells": 0,
    "complexity": 0,
    "coverage": 0
  },
  "tests": {
    "detected": true,
    "enabled": false,
    "test_command_detected": "npm test",
    "executed": false,
    "successes": 0,
    "errors": 0,
    "exit_code": null,
    "output_summary": null
  },
  "created_at": "..."
}
```

## comparison_results

Purpose: progressive comparison from older to newer versions/commits.

```json
{
  "run_id": "uuid",
  "from_temporary_repository_id": "uuid",
  "to_temporary_repository_id": "uuid",
  "from_version": "v1.8.9",
  "to_version": "v2.9.0",
  "from_commit_sha": "...",
  "to_commit_sha": "...",
  "ordering": "oldest_to_newest",
  "metrics": {
    "bugs": {
      "from": 10,
      "to": 8,
      "delta": -2,
      "direction": "lower_is_better",
      "classification": "A_MELHOROU"
    },
    "coverage": {
      "from": 60,
      "to": 58,
      "delta": -2,
      "direction": "higher_is_better",
      "classification": "B_PIOROU"
    }
  },
  "overall_classification": "A_MELHOROU|B_PIOROU|MIXED|NEUTRAL",
  "created_at": "..."
}
```

## senior_assessments

Purpose: LLM-based senior analyses before final synthesis.

```json
{
  "run_id": "uuid",
  "assessment_id": "uuid",
  "assessment_type": "risk|code",
  "agent": "senior_risk_agent|senior_code_agent",
  "input_collections": ["code_analysis_results", "comparison_results"],
  "findings": [
    {
      "title": "Security risk increased",
      "severity": "low|medium|high",
      "evidence": [
        {
          "collection": "comparison_results",
          "field": "metrics.vulnerabilities.delta",
          "value": 3
        }
      ],
      "interpretation": "..."
    }
  ],
  "unsupported_claims": [],
  "created_at": "..."
}
```

## llm_reports

Purpose: final humanized report.

```json
{
  "run_id": "uuid",
  "report_id": "uuid",
  "input_assessments": ["assessment_id_1", "assessment_id_2"],
  "report": "Human-readable explanation...",
  "evidence_summary": [
    {
      "source_collection": "comparison_results",
      "source_field": "metrics.bugs.delta",
      "value": -2
    }
  ],
  "limitations": ["Only modified files were analyzed in temporary repositories."],
  "unsupported_claims": [],
  "created_at": "..."
}
```

## agent_logs

Purpose: auditable event log.

```json
{
  "run_id": "uuid",
  "agent": "git_agent",
  "event": "RECEIVED|STARTED|DONE|FAILED|SENT",
  "ontology": "START_PIPELINE",
  "message": "...",
  "data": {},
  "created_at": "..."
}
```
