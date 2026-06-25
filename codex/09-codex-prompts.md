# 09 — Codex Prompts

Use one prompt at a time. Do not ask Codex to implement the full architecture at once.

## Prompt 1 — Add contracts only

```text
Implement only the shared contracts for the Hierarchical Agents pipeline.

Read:
- AGENTS.md
- codex/00-project-standard.md
- codex/01-hierarchical-agent-architecture.md
- codex/02-message-contracts.md
- codex/03-persistence-contracts.md

Tasks:
1. Create DTOs/value objects for the message contracts.
2. Create enums for stages, statuses, strategies, granularity and metric directions.
3. Do not change existing runtime flow yet.
4. Do not move existing agents.
5. Do not alter endpoints.
6. Run mvn test, mvn package and git diff --check.

Stop after this step and summarize the diff.
```

## Prompt 2 — Add persistence repositories

```text
Implement only MongoDB repositories for the new hierarchical pipeline.

Read:
- codex/03-persistence-contracts.md

Tasks:
1. Create repositories for all required collections.
2. Do not change agents yet.
3. Do not alter existing collections.
4. Use English snake_case fields.
5. Add minimal tests where feasible.
6. Run mvn test, mvn package and git diff --check.

Stop after this step and summarize the diff.
```

## Prompt 3 — CoordinatorAgent orchestration

```text
Implement only the CoordinatorAgent orchestration layer for the hierarchical pipeline.

Rules:
1. CoordinatorAgent receives UI request and creates pipeline_runs.
2. CoordinatorAgent calls GitAgent first.
3. CoordinatorAgent must not clone repositories or implement specialist logic.
4. Preserve existing request format compatibility.
5. Do not implement GitStrategistAgent yet.
6. Run mvn test, mvn package and git diff --check.

Stop after this step.
```

## Prompt 4 — GitAgent storage

```text
Implement only GitAgent repository storage responsibilities.

Rules:
1. GitAgent receives command from CoordinatorAgent.
2. GitAgent clones or fetches repository in /data/git-repositories.
3. GitAgent persists git_repositories metadata.
4. GitAgent sends GIT_REPOSITORY_READY or GIT_REPOSITORY_FAILED to CoordinatorAgent.
5. GitAgent must not select versions.
6. GitAgent must not create temporary repositories.
7. Run mvn test, mvn package and git diff --check.

Stop after this step.
```

## Prompt 5 — GitStrategistAgent

```text
Implement GitStrategistAgent.

Class name: GitStrategistAgent
JADE local name: git_strategist_agent

Responsibilities:
1. Receive START_GIT_STRATEGY from CoordinatorAgent.
2. Read tags from repository_path.
3. Use tags as the version source.
4. Implement major and minor strategies.
5. Support granularity=version and granularity=commit.
6. For commit granularity, limit to one minor version and max 30 commits.
7. Create temporary repositories in /data/repos_temp.
8. Temporary repositories must contain only modified files.
9. Name temporary repositories yyyyMMddHHmmss_<shortSha>_<version>.
10. Persist version_selections and temporary_repositories.
11. Send REPOS_READY or REPOS_FAILED to CoordinatorAgent.
12. Run mvn test, mvn package and git diff --check.

Stop after this step.
```

## Prompt 6 — CodeAnalyzerAgent

```text
Implement CodeAnalyzerAgent for the new hierarchical pipeline.

Responsibilities:
1. Receive START_CODE_ANALYSIS from CoordinatorAgent.
2. Analyze each temporary repository with SonarQube.
3. Detect test commands.
4. Execute tests only if TEST_EXECUTION_ENABLED=true.
5. Persist code_analysis_results.
6. Send CODE_ANALYSIS_DONE or CODE_ANALYSIS_FAILED.
7. Run mvn test, mvn package and git diff --check.

Stop after this step.
```

## Prompt 7 — ComparatorAgent

```text
Implement ComparatorAgent.

Responsibilities:
1. Receive START_COMPARISON.
2. Read code_analysis_results by run_id.
3. Order records by committer_date oldest to newest.
4. Compare progressively: older -> newer.
5. Apply metric direction policy.
6. Persist comparison_results.
7. Send COMPARISON_DONE or COMPARISON_FAILED.
8. Run mvn test, mvn package and git diff --check.

Stop after this step.
```

## Prompt 8 — Senior agents

```text
Implement SeniorRiskAgent and SeniorCodeAgent.

Rules:
1. Both may use LLM internally.
2. Both must only use persisted data from MongoDB.
3. Both must cite evidence.
4. SeniorRiskAgent persists assessment_type=risk.
5. SeniorCodeAgent persists assessment_type=code.
6. Both persist in senior_assessments.
7. Both notify CoordinatorAgent.
8. Run mvn test, mvn package and git diff --check.

Stop after this step.
```

## Prompt 9 — LLMAgent synthesis

```text
Update LLMAgent to synthesize the final report.

Rules:
1. Read both senior assessments.
2. Read validated metrics and comparison results if needed.
3. Use only persisted evidence.
4. Include limitations.
5. Include unsupported_claims as an empty list when none exist.
6. Persist final report in llm_reports.
7. Send LLM_REPORT_DONE or LLM_REPORT_FAILED.
8. CoordinatorAgent must mark pipeline DONE after LLM_REPORT_DONE.
9. Run mvn test, mvn package and git diff --check.

Stop after this step.
```

## Prompt 10 — UI

```text
Implement UI support for the hierarchical pipeline.

Read:
- codex/07-ui-contract.md

Rules:
1. Preserve existing request format compatibility.
2. Show pipeline status by agent.
3. Show selected versions/commits.
4. Show temporary repositories.
5. Show code analysis results.
6. Show comparison results.
7. Show both senior assessments.
8. Show final LLM report.
9. Do not rewrite the UI framework.
10. Run frontend syntax checks where possible.
11. Run mvn test, mvn package and git diff --check.

Stop after this step.
```


## Prompt 11 -Correções
```text
Prompt para mandar ao Codex

Corrija somente dois problemas do fluxo hierárquico atual.

Não faça refatoração arquitetural ampla.
Não renomeie agentes.
Não altere endpoints.
Não altere ontologias JADE existentes, exceto se for estritamente necessário preservar o fluxo.
Não altere nomes de coleções Mongo.
Não altere o padrão de projeto definido em AGENTS.md e codex/.

Problema 1 — Ordem incorreta das comparações progressivas

Hoje as comparações estão sendo exibidas assim:

5.4.112 -> 4.4.14
4.4.14 -> 6.1.1

Isso está errado.

A ordem correta deve ser do mais antigo para o mais recente:

4.4.14 -> 5.4.112
5.4.112 -> 6.1.1

Tarefas:

Verifique onde a ordem das versões/repositórios temporários é definida:
GitStrategistAgent;
serviço de seleção de versões;
criação de temporary_repositories;
ComparatorAgent;
serviço de comparação;
camada de UI, se houver renderização baseada em ordem recebida.
A ordenação progressiva deve ser determinística e explícita.
Preferência:
usar campo version_order, comparison_order ou sequence_index persistido no Mongo;
ordenar do mais antigo para o mais recente;
depois comparar pares adjacentes.
Se o campo de ordenação ainda não existir, crie e persista em temporary_repositories:
version_order: número inteiro;
version: versão original;
commit_sha;
committer_date;
author_date;
temporary_repository_path.
Para seleção por versão:
ordenar versões SemVer do menor para o maior antes de comparar;
exemplo: 4.4.14, 5.4.112, 6.1.1.
Para seleção por commit:
ordenar por committer_date ASC;
em caso de empate, ordenar por commit_sha ASC;
respeitar MAX_COMMITS_PER_MINOR=30.
O ComparatorAgent deve:
carregar os registros de temporary_repositories;
ordenar por version_order ASC ou comparison_order ASC;
montar pares progressivos adjacentes;
comparar anterior -> posterior;
persistir comparison_results com:
from_version;
to_version;
from_commit_sha;
to_commit_sha;
from_order;
to_order;
metrics;
overall_classification.
A UI deve exibir a ordem recebida de comparison_results sem reordenar incorretamente.

Critério de aceite:

A tela deve mostrar:
4.4.14 -> 5.4.112
5.4.112 -> 6.1.1
Nunca deve mostrar:
5.4.112 -> 4.4.14
quando a análise for progressiva do mais antigo para o mais recente.

Problema 2 — Relatório final do LLMAgent muito genérico

O relatório final deve ser gerado com prompt estrito.

Tarefas:

Localize a classe que monta o prompt do LLMAgent.
Substitua o prompt atual por uma versão estrita.
O LLMAgent deve receber:
dados persistidos em code_analysis_results;
dados persistidos em comparison_results;
relatório do SeniorRiskAgent;
relatório do SeniorCodeAgent;
selected_metrics;
metadados da run.
O LLMAgent deve usar somente dados presentes no JSON.
O LLMAgent não pode inventar números.
O LLMAgent não pode usar conhecimento externo.
O LLMAgent não pode mencionar métricas fora de selected_metrics.
Se o dado estiver ausente, deve escrever "NOT AVAILABLE".
Se não houver dados suficientes, deve retornar exatamente:
ERROR: INSUFFICIENT DATA

Use este prompt para análise longitudinal:

ROLE:
You are a STRICT longitudinal software-evolution analysis agent.

CONSTRAINTS:

Use ONLY the provided JSON data
Analyze ONLY metrics listed in selected_metrics
Do NOT introduce new numerical values
Do NOT use prior knowledge
Discuss only versions, commits, comparisons, senior reports, and metrics present in the JSON
Do NOT mention or infer metrics that are not listed in selected_metrics
You may use comparison_results, code_analysis_results, senior_risk_report, senior_code_report, temporary_repositories, and version_selections as evidence when present
Do NOT claim strong causality; use cautious language such as "coincides with", "may be associated with", "suggests", "there is evidence that"

NUMERICAL CONSISTENCY RULE:

Every number in your response MUST exist in the JSON
If a value is absent, write "NOT AVAILABLE"
Do NOT estimate growth rates or percentages unless those values are explicitly present
Do NOT create totals, averages, rankings, or scores unless they already exist in the JSON

MISSING DATA RULES:

Missing metric -> "NOT AVAILABLE"
Empty Sonar measures -> ALL code metrics = "NOT AVAILABLE"
Missing test execution data -> "NOT AVAILABLE"
Missing senior report -> "NOT AVAILABLE"
Do NOT estimate or infer missing values

PROHIBITED ACTIONS:

Invent numbers
Use external knowledge
Generalize beyond JSON
Mention metrics not listed in selected_metrics
Infer causes not supported by comparison_results or senior reports

SELF-VALIDATION:
Before answering, verify:

No new numbers were introduced
Every metric mentioned is listed in selected_metrics
All missing values are "NOT AVAILABLE"
Every recommendation is grounded in the JSON
Output format is strictly followed

FAIL CONDITIONS:
If any rule is violated, output EXACTLY:
ERROR: INSUFFICIENT DATA

DATA (JSON):
<<<START_JSON>>>
{{INPUT_JSON}}
<<<END_JSON>>>

OUTPUT FORMAT (STRICT):

Evolution Summary
Exactly 3 bullet points about the project's evolution across the analyzed versions
Version Interval Analysis
Interval: from_version -> to_version
Classification:
Evidence:
Metric Evolution By Version
Version: selected_metric = Value
Key Findings
Bullet list only
Each item must cite evidence from JSON fields
Senior Risk Analysis
Use senior_risk_report only
If absent, write "NOT AVAILABLE"
Senior Code Analysis
Use senior_code_report only
If absent, write "NOT AVAILABLE"
Risks and Hypotheses
Evidence-based hypotheses only
Use cautious language:
"coincides with"
"may be associated with"
"suggests"
"there is evidence that"
Evidence Limitations
State insufficient or missing Git, Sonar, test, comparison, or senior-agent data explicitly
Prioritized Practical Recommendations
[Priority: High | Medium | Low] Recommendation grounded in the JSON
Final Technical Conclusion
One short paragraph
No new metrics
No external knowledge

Validações obrigatórias:

cd agentes_jade && mvn test
cd agentes_jade && mvn package
git diff --check

Pare ao final e retorne:

causa da ordenação errada;
arquivos alterados;
como a nova ordem foi garantida;
onde o novo prompt foi aplicado;
resultado dos testes;
resultado do build.
Observação importante

Mesmo que você queira ordenar por committer_date, para versões como 4.4.14, 5.4.112, 6.1.1, eu recomendo o seguinte:

Seleção por version = ordenar por SemVer ASC
Seleção por commit = ordenar por committer_date ASC

Isso evita casos em que uma tag antiga foi criada ou retocada depois e bagunça a sequência histórica.

Então a regra mais estável fica:

granularity = version -> SemVer ASC
granularity = commit -> committer_date ASC

Esse ajuste deve resolver a comparação invertida sem mexer no restante da arquitetura.
```