# 00 — Project Standard

## Architectural pattern

The project must use the **Orchestrator-Worker** pattern.

The system is organized as a supervised pipeline where the `CoordinatorAgent` manages the execution flow and specialist agents perform isolated tasks.

## Main objective

Given a Git repository, the system must analyze software quality evolution across selected versions or commits, store validated metrics in MongoDB, compare metric trends, generate senior-level analyses, and produce a final humanized LLM report.

## Accepted input format

The system must keep compatibility with the existing input format used by the UI/dashboard.

The normalized internal command must contain:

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

Aliases may be accepted for backward compatibility, but internal fields must be normalized to English and `snake_case`.

## Versioning strategy

Supported strategies:

```text
major
minor
```

### Major strategy

Use one version per major line.

Example:

```text
versioning_strategy = major
version_count = 3
result = latest v3.x, latest v2.x, latest v1.x
```

### Minor strategy

Use one version per minor line.

Example:

```text
versioning_strategy = minor
version_count = 3
result = latest v3.3.x, latest v3.2.x, latest v3.1.x
```

## Version source

The MVP must use **Git tags** as the source of versions.

The implementation must:

1. list Git tags;
2. normalize SemVer-like tags;
3. ignore invalid tags;
4. ignore prerelease tags unless explicitly supported later;
5. sort versions semantically;
6. select versions according to `major` or `minor` strategy.

## Granularity

Supported values:

```text
version
commit
```

### version granularity

Create one temporary repository per selected version.

### commit granularity

Create one temporary repository per selected commit.

Restrictions:

1. commit granularity is limited to one selected minor version;
2. process at most `MAX_COMMITS_PER_MINOR=30` commits;
3. order commits by `committer_date`;
4. persist truncation metadata when the limit is applied.

## Temporary repository standard

Temporary repository names must follow:

```text
yyyyMMddHHmmss_<shortSha>_<version>
```

Example:

```text
20260624153022_e11e8bb_v3.0.1
```

The temporary repository must contain only files modified in the target commit or selected version diff.

## Commit dates

Use `committer_date` for ordering.

Persist both:

```json
{
  "author_date": "2026-06-24T15:30:22Z",
  "committer_date": "2026-06-24T15:30:22Z"
}
```

## Test execution

MVP rules:

1. detect test commands;
2. persist `test_command_detected`;
3. only execute tests when `TEST_EXECUTION_ENABLED=true`;
4. never fail the whole pipeline only because tests are absent.

## Agent naming

Use:

```text
CoordinatorAgent
GitAgent
GitStrategistAgent
CodeAnalyzerAgent
ComparatorAgent
SeniorRiskAgent
SeniorCodeAgent
LLMAgent
```

JADE local/service names:

```text
coordinator_agent

git_agent

git_strategist_agent

code_analyzer_agent

comparator_agent

senior_risk_agent

senior_code_agent

llm_agent
```
