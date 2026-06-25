# 04 — Agent Responsibilities

## CoordinatorAgent

Role: orchestrator.

Responsibilities:

1. receive requests from UI;
2. normalize payloads;
3. create `pipeline_runs`;
4. call `GitAgent`;
5. wait for `GIT_REPOSITORY_READY`;
6. call `GitStrategistAgent`;
7. wait for `REPOS_READY`;
8. call `CodeAnalyzerAgent`;
9. wait for `CODE_ANALYSIS_DONE`;
10. call `ComparatorAgent`;
11. wait for `COMPARISON_DONE`;
12. call `SeniorRiskAgent` and `SeniorCodeAgent`;
13. wait for both senior analyses;
14. call `LLMAgent`;
15. finalize the process when `LLM_REPORT_DONE` is received.

Must not:

1. clone Git repositories;
2. select versions;
3. create temporary repositories;
4. run SonarQube;
5. compare metrics;
6. perform senior interpretation;
7. generate final LLM reports.

## GitAgent

Role: repository intake and persistent storage.

Receives from `CoordinatorAgent`:

```json
{
  "run_id": "...",
  "repository_url": "...",
  "versioning_strategy": "major|minor",
  "version_count": 3,
  "granularity": "version|commit"
}
```

Responsibilities:

1. clone or update repository in persistent volume;
2. store metadata in `git_repositories`;
3. notify `CoordinatorAgent` with `GIT_REPOSITORY_READY` or `GIT_REPOSITORY_FAILED`.

Persistent volume:

```text
/data/git-repositories
```

Recommended services:

```text
GitRepositoryStorageService
GitRepositoryIntakeService
GitRepositoryRepository
```

## GitStrategistAgent

Role: version selection and temporary repository generation.

Class name:

```text
GitStrategistAgent
```

JADE local name:

```text
git_strategist_agent
```

Receives from `CoordinatorAgent`:

```json
{
  "run_id": "...",
  "repository_path": "/data/git-repositories/project",
  "versioning_strategy": "major|minor",
  "version_count": 3,
  "granularity": "version|commit",
  "max_commits_per_minor": 30
}
```

Responsibilities:

1. list Git tags;
2. normalize SemVer-like versions;
3. identify the latest project version;
4. select versions according to strategy:
   - major: one latest version per major;
   - minor: one latest version per minor;
5. if `granularity=version`, create one temporary repository per selected version;
6. if `granularity=commit`, select commits from a single minor version, limited to 30;
7. create temporary repositories containing only modified files;
8. name temporary repositories using `yyyyMMddHHmmss_<shortSha>_<version>`;
9. write `repo_metadata.json` inside each temporary repository;
10. persist data in `version_selections` and `temporary_repositories`;
11. notify `CoordinatorAgent` with `REPOS_READY`.

Persistent temporary volume:

```text
/data/repos_temp
```

Recommended services:

```text
GitTagVersionDiscoveryService
VersionSelectionService
TemporaryRepositoryService
GitChangedFilesService
VersionSelectionRepository
TemporaryRepositoryRepository
```

## CodeAnalyzerAgent

Role: static analysis and optional test execution.

Receives from `CoordinatorAgent` after `REPOS_READY`.

Responsibilities:

1. read temporary repositories;
2. execute SonarQube analysis for each temporary repository;
3. detect test commands;
4. run tests only when `TEST_EXECUTION_ENABLED=true`;
5. persist results in `code_analysis_results`;
6. notify `CoordinatorAgent` with `CODE_ANALYSIS_DONE`.

Test detection examples:

```text
package.json -> npm test / yarn test / pnpm test
pom.xml -> mvn test
build.gradle -> gradle test
composer.json -> composer test / phpunit
```

## ComparatorAgent

Role: progressive comparison.

Responsibilities:

1. read `code_analysis_results`;
2. order records by `committer_date`, oldest to newest;
3. compare progressively:

```text
v1.8.9 -> v2.9.0
v2.9.0 -> v3.0.1
```

4. compare each metric individually;
5. classify each metric as:

```text
A_MELHOROU
B_PIOROU
NEUTRAL
```

6. persist results in `comparison_results`;
7. notify `CoordinatorAgent` with `COMPARISON_DONE`.

Metric directions:

```json
{
  "bugs": "lower_is_better",
  "vulnerabilities": "lower_is_better",
  "security_hotspots": "lower_is_better",
  "code_smells": "lower_is_better",
  "complexity": "lower_is_better",
  "coverage": "higher_is_better",
  "tests.successes": "higher_is_better",
  "tests.errors": "lower_is_better"
}
```

## SeniorRiskAgent

Role: LLM-based risk assessment.

Responsibilities:

1. read validated metrics and comparison results;
2. identify risks in:
   - security;
   - reliability;
   - maintainability;
   - regression probability;
3. cite persisted evidence;
4. persist report in `senior_assessments` with `assessment_type=risk`;
5. notify `CoordinatorAgent` with `SENIOR_RISK_DONE`.

Must not:

1. invent data;
2. use unsupported external assumptions;
3. produce final user-facing report.

## SeniorCodeAgent

Role: LLM-based code pattern assessment.

Responsibilities:

1. read validated metrics, temporary repository metadata and comparison results;
2. identify code patterns, structural risks and possible improvement areas;
3. cite persisted evidence;
4. persist report in `senior_assessments` with `assessment_type=code`;
5. notify `CoordinatorAgent` with `SENIOR_CODE_DONE`.

Must not:

1. invent data;
2. use unsupported external assumptions;
3. produce final user-facing report.

## LLMAgent

Role: final synthesis.

Responsibilities:

1. read both senior assessments;
2. read validated metrics and comparisons when needed;
3. select the strongest supported findings;
4. resolve contradictions between `SeniorRiskAgent` and `SeniorCodeAgent`;
5. produce a humanized final report;
6. persist final report in `llm_reports`;
7. notify `CoordinatorAgent` with `LLM_REPORT_DONE`.

Must not:

1. use facts not present in MongoDB;
2. add unsupported recommendations;
3. hide limitations;
4. overwrite senior assessments.
