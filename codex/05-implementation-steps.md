# 05 — Implementation Steps

## Strategy

Implement in small steps. Do not refactor everything at once.

Each step must end with:

```bash
cd agentes_jade && mvn test
cd agentes_jade && mvn package
git diff --check
```

## Step 0 — Stabilization checkpoint

1. Ensure current project compiles.
2. Ensure Docker Compose builds.
3. Ensure JADE container starts.
4. Do not implement new architecture before this passes.

Acceptance criteria:

```text
mvn test passes
mvn package passes
docker compose build jade passes
```

## Step 1 — Create contracts and shared models

Create shared DTOs/value objects:

```text
PipelineRunCommand
RepositoryReadyMessage
GitStrategyCommand
TemporaryRepositoryDescriptor
CodeAnalysisCommand
ComparisonCommand
SeniorAssessmentCommand
LlmSynthesisCommand
```

Create enums:

```text
VersioningStrategy: MAJOR, MINOR
Granularity: VERSION, COMMIT
AgentStatus: PENDING, RUNNING, DONE, FAILED
PipelineStage: GIT, STRATEGY, CODE_ANALYSIS, COMPARISON, SENIOR_RISK, SENIOR_CODE, LLM, DONE, FAILED
MetricDirection: LOWER_IS_BETTER, HIGHER_IS_BETTER
MetricClassification: A_MELHOROU, B_PIOROU, NEUTRAL
```

Do not change agent flow yet.

## Step 2 — Persistence layer

Create repositories:

```text
PipelineRunRepository
GitRepositoryRepository
VersionSelectionRepository
TemporaryRepositoryRepository
CodeAnalysisResultRepository
ComparisonResultRepository
SeniorAssessmentRepository
LlmReportRepository
AgentLogRepository
```

Do not place MongoDB code inside agents.

## Step 3 — CoordinatorAgent orchestration shell

Adjust `CoordinatorAgent` to orchestrate the new pipeline.

It must:

1. receive UI request;
2. normalize payload;
3. create `pipeline_runs`;
4. dispatch to `GitAgent`;
5. update status after each agent response;
6. dispatch next agent.

Do not implement specialist logic inside `CoordinatorAgent`.

## Step 4 — GitAgent

Implement:

```text
GitRepositoryStorageService
GitRepositoryIntakeService
```

`GitAgent` must:

1. receive command from `CoordinatorAgent`;
2. clone/fetch repository in `/data/git-repositories`;
3. persist metadata;
4. return `GIT_REPOSITORY_READY`.

## Step 5 — GitStrategistAgent

Create `GitStrategistAgent` with local JADE name:

```text
git_strategist_agent
```

Implement services:

```text
GitTagVersionDiscoveryService
VersionSelectionService
TemporaryRepositoryService
GitChangedFilesService
```

Responsibilities:

1. read Git tags;
2. normalize SemVer-like tags;
3. select versions by major/minor;
4. support `version` and `commit` granularity;
5. limit commit granularity to 30 commits in one minor version;
6. create temporary repositories with only modified files;
7. persist metadata;
8. return `REPOS_READY`.

## Step 6 — CodeAnalyzerAgent

Implement services:

```text
SonarQubeAnalysisService
TestCommandDetectionService
OptionalTestExecutionService
CodeAnalysisPersistenceService
```

Rules:

1. run SonarQube for each temporary repository;
2. detect tests always;
3. execute tests only when `TEST_EXECUTION_ENABLED=true`;
4. persist results in `code_analysis_results`.

## Step 7 — ComparatorAgent

Create or update `ComparatorAgent`.

Implement:

```text
ProgressiveComparisonService
MetricDirectionPolicy
MetricClassificationService
```

Rules:

1. order by `committer_date` oldest to newest;
2. compare consecutive versions/commits;
3. classify metrics according to direction;
4. persist `comparison_results`.

## Step 8 — SeniorRiskAgent

Create `SeniorRiskAgent`.

It may use LLM internally, but must:

1. use only persisted data;
2. cite evidence;
3. persist structured findings in `senior_assessments`;
4. set `assessment_type=risk`.

## Step 9 — SeniorCodeAgent

Create `SeniorCodeAgent`.

It may use LLM internally, but must:

1. use only persisted data;
2. cite evidence;
3. analyze code patterns and maintainability indicators;
4. persist structured findings in `senior_assessments`;
5. set `assessment_type=code`.

## Step 10 — LLMAgent final synthesis

Update `LLMAgent` to:

1. wait for both senior assessments;
2. read validated data from MongoDB;
3. synthesize a final report;
4. include limitations;
5. persist in `llm_reports`;
6. notify `CoordinatorAgent`.

## Step 11 — UI

Implement UI changes described in `07-ui-contract.md`.

## Step 12 — End-to-end validation

Run the full pipeline with a small repository.

Avoid WordPress for first validation because large repositories may be slow.

Suggested first test repository:

```text
small public repository with tags and simple structure
```

Then test WordPress after the pipeline is stable.
