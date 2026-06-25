# 06 — Validation Checklist

## Build validation

Run after every step:

```bash
cd agentes_jade && mvn test
cd agentes_jade && mvn package
git diff --check
```

Docker validation:

```bash
docker compose build jade
docker compose up -d
docker logs jade -f
```

## JADE validation

Confirm agents start and register:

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

## HTTP validation

UI request must create a `pipeline_runs` document.

Check:

```text
pipeline_runs.current_stage = GIT
agent_status.git_agent = running
```

## GitAgent validation

Expected:

1. repository cloned or fetched;
2. document created in `git_repositories`;
3. `GIT_REPOSITORY_READY` sent to CoordinatorAgent.

Volume:

```bash
ls -la /data/git-repositories
```

## GitStrategistAgent validation

Expected:

1. tags discovered;
2. selected versions persisted;
3. temporary repositories created;
4. `repo_metadata.json` created in each temporary repository;
5. `REPOS_READY` sent to CoordinatorAgent.

Check collections:

```text
version_selections
temporary_repositories
```

## CodeAnalyzerAgent validation

Expected:

1. SonarQube analysis executed for each temporary repository;
2. tests detected;
3. tests not executed unless `TEST_EXECUTION_ENABLED=true`;
4. results persisted in `code_analysis_results`.

## ComparatorAgent validation

Expected:

1. results ordered by `committer_date`;
2. comparisons generated oldest to newest;
3. metric-level classification applied;
4. results persisted in `comparison_results`.

## SeniorRiskAgent validation

Expected:

1. reads only MongoDB data;
2. creates risk assessment;
3. cites evidence;
4. persists `assessment_type=risk`.

## SeniorCodeAgent validation

Expected:

1. reads only MongoDB data;
2. creates code pattern assessment;
3. cites evidence;
4. persists `assessment_type=code`.

## LLMAgent validation

Expected:

1. reads both senior assessments;
2. reads validated data when needed;
3. produces final report;
4. persists in `llm_reports`;
5. sends `LLM_REPORT_DONE`;
6. CoordinatorAgent marks pipeline as `DONE`.

## UI validation

The UI must show:

1. repository URL;
2. selected strategy;
3. selected versions/commits;
4. agent status timeline;
5. SonarQube metrics;
6. test detection/execution status;
7. comparison results;
8. senior risk analysis;
9. senior code analysis;
10. final LLM report.

## Failure validation

Force failures and check that pipeline stops safely:

1. invalid repository URL;
2. repository without SemVer tags;
3. SonarQube unavailable;
4. LLM unavailable;
5. empty temporary repository;
6. commit granularity with more than 30 commits.

Expected:

1. `pipeline_runs.failed=true` when fatal;
2. `agent_logs` records error;
3. UI shows failure reason;
4. no next agent is called after fatal failure.
