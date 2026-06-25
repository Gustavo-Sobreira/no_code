# 01 — Orchestrator-Worker

## Target architecture

The system follows a hierarchical pipeline controlled by `CoordinatorAgent`.

```text
UI
  -> CoordinatorAgent
  -> GitAgent
  -> GitStrategistAgent
  -> CodeAnalyzerAgent
  -> ComparatorAgent
  -> SeniorRiskAgent
  -> SeniorCodeAgent
  -> LLMAgent
  -> MongoDB
  -> UI
```

## Role of CoordinatorAgent

`CoordinatorAgent` is the orchestrator.

Responsibilities:

1. receive execution requests from the UI;
2. normalize request payloads;
3. create `pipeline_runs` documents;
4. dispatch messages to specialist agents;
5. track agent status;
6. handle failures;
7. decide the next pipeline step;
8. finalize the process after `LLMAgent` stores the final report.

Restrictions:

1. do not clone repositories inside `CoordinatorAgent`;
2. do not detect versions inside `CoordinatorAgent`;
3. do not run SonarQube inside `CoordinatorAgent`;
4. do not compare metrics inside `CoordinatorAgent`;
5. do not generate senior analysis inside `CoordinatorAgent`;
6. do not call LLM providers directly inside `CoordinatorAgent`.

## Internal pattern per agent

Every agent must follow:

```text
Agent
  -> Behaviour
  -> UseCase / Service
  -> Repository / Gateway / Client
```

Example:

```text
GitAgent
  -> GitRequestBehaviour or GitCommandBehaviour
  -> GitRepositoryIntakeService
  -> GitRepositoryStorageService
  -> GitRepositoryRepository
```

## Agent communication

All communication between agents must use JADE messages with explicit ontologies.

Every message must include:

```json
{
  "run_id": "...",
  "source_agent": "...",
  "target_agent": "...",
  "created_at": "..."
}
```

## Persistent state

Do not rely only on in-memory state.

Every relevant transition must be persisted in MongoDB:

```text
pipeline_runs
agent_logs
```

Specialized outputs must be persisted in their dedicated collections.

## Failure handling

If an agent fails:

1. persist error in `agent_logs`;
2. update `pipeline_runs.current_stage`;
3. mark the relevant agent status as `failed`;
4. notify `CoordinatorAgent` with a failure ontology;
5. do not continue to the next agent unless explicitly safe.

## Senior analysis architecture

There are two senior agents:

```text
SeniorRiskAgent
SeniorCodeAgent
```

Both may use LLM internally, but they must write structured reports to MongoDB.

`LLMAgent` receives both senior reports and produces a final synthesized report using the best supported data.

## LLM factuality rule

LLM-based agents must use only:

1. persisted SonarQube metrics;
2. persisted test results;
3. persisted comparison results;
4. persisted repository metadata;
5. persisted senior analyses.

They must not use external assumptions or unsupported claims.
