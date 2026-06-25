# 07 — UI Contract

## Purpose

The UI must allow the user to start and monitor a hierarchical agent pipeline.

## Input form

The UI must collect:

```text
repository_url
versioning_strategy: major | minor
version_count: integer
granularity: version | commit
selected_metrics: optional list
```

Keep compatibility with the previous request format.

## Submission

The UI sends the request to `CoordinatorAgent`.

The Coordinator normalizes the payload and creates a `pipeline_runs` document.

## Required UI sections

### 1. Pipeline status

Show status for:

```text
GitAgent
GitStrategistAgent
CodeAnalyzerAgent
ComparatorAgent
SeniorRiskAgent
SeniorCodeAgent
LLMAgent
```

Possible values:

```text
pending
running
done
failed
```

### 2. Repository information

Show:

```text
repository_url
repository_path
storage_action
versioning_strategy
version_count
granularity
```

### 3. Version selection

Show selected versions or commits from `version_selections`.

Fields:

```text
version
commit_sha
short_sha
author_date
committer_date
truncated
```

### 4. Temporary repositories

Show rows from `temporary_repositories`:

```text
temporary_repository_path
version
commit_sha
changed_files count
metadata_file
```

### 5. Code analysis results

Show rows from `code_analysis_results`:

```text
version
commit_sha
bugs
vulnerabilities
security_hotspots
code_smells
complexity
coverage
tests.detected
tests.enabled
tests.executed
tests.successes
tests.errors
```

### 6. Comparison results

Show progressive comparison:

```text
v1.8.9 -> v2.9.0
v2.9.0 -> v3.0.1
```

For each metric:

```text
from
to
delta
classification
```

### 7. Senior reports

Show:

```text
SeniorRiskAgent assessment
SeniorCodeAgent assessment
```

Each finding must display evidence.

### 8. Final LLM report

Show final report from `llm_reports`.

Also show:

```text
evidence_summary
limitations
unsupported_claims
```

## Polling or SSE

The UI may use either polling or SSE.

Recommended MVP:

```text
poll /api/pipeline-runs/{run_id}
```

Optional later:

```text
SSE /api/pipeline-runs/{run_id}/events
```

## UI non-regression rules

1. Do not break existing dashboard routes without a compatibility redirect.
2. Do not remove existing execution list until the new pipeline list works.
3. Do not assume all collections are filled at once.
4. Render partial results as they appear.
5. A failed agent must show the failure reason.
6. Empty sections must show an explicit empty state, not crash.
