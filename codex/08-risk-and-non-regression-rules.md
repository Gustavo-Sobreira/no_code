# 08 — Risk and Non-Regression Rules

## Main risk

The biggest project risk is uncontrolled refactoring.

Do not perform broad refactors while implementing the hierarchical pipeline.

## Prohibited changes without explicit approval

1. Renaming existing endpoints.
2. Removing existing payload compatibility.
3. Removing existing agents before replacements are validated.
4. Moving many classes in one step.
5. Rewriting the UI in a framework.
6. Changing Docker Compose service names without need.
7. Changing MongoDB field names in existing collections without migration.
8. Letting `CoordinatorAgent` become a monolith again.
9. Letting `GitAgent` perform version strategy logic.
10. Letting `LLMAgent` invent unsupported facts.

## Implementation discipline

Each change must be small.

Recommended branch pattern:

```text
feature/hierarchical-contracts
feature/hierarchical-git-agent
feature/hierarchical-git-strategist
feature/hierarchical-code-analyzer
feature/hierarchical-comparator
feature/hierarchical-senior-agents
feature/hierarchical-llm-synthesis
feature/hierarchical-ui
```

## Commit discipline

Each commit should have one purpose:

```text
chore: add hierarchical agent contracts
feat: add pipeline run repository
feat: add git strategist agent shell
feat: add version selection from tags
feat: add temporary repository generation
fix: preserve old request payload format
```

## LLM safety rules

LLM-based agents must produce structured output with:

```text
findings
evidence
limitations
unsupported_claims
```

If evidence is missing, the agent must write:

```text
NOT_SUPPORTED_BY_AVAILABLE_DATA
```

## Temporary repository risk

The user decided temporary repositories must contain only modified files.

Risk:

```text
SonarQube may produce incomplete metrics because project context is missing.
```

Mitigation:

1. persist this limitation in `llm_reports.limitations`;
2. include file count and changed files in `temporary_repositories`;
3. later consider adding optional full snapshot mode.

## Commit granularity risk

Commit granularity can explode processing cost.

Rules:

1. limit to one minor version;
2. limit to 30 commits;
3. persist `truncated=true` if truncation occurs;
4. report truncation in final LLM limitations.

## Validation before merging

A branch can be merged only if:

```text
mvn test passes
mvn package passes
docker compose build jade passes
git diff --check passes
basic UI smoke test passes
```
