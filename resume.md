# Arquitetura técnica do SMA QA Metrics

## 1. Visão geral

O **SMA QA Metrics** é uma aplicação multiagente para análise longitudinal da qualidade de software. A partir da URL de um repositório Git, o sistema:

1. clona ou atualiza o repositório;
2. seleciona versões ou commits;
3. cria recortes temporários contendo somente os arquivos modificados;
4. analisa cada recorte com SonarQube e, opcionalmente, executa testes;
5. compara as métricas em ordem cronológica;
6. produz avaliações especializadas de risco e código;
7. sintetiza um relatório final, usando apenas evidências persistidas;
8. apresenta o andamento e os resultados em uma interface web.

O núcleo foi escrito em **Java 17** e usa **JADE** para os agentes, **MongoDB** para estado e resultados, **SonarQube** para análise estática, **PostgreSQL** como banco do SonarQube e **Gemini** como provedor opcional de LLM.

O padrão arquitetural é **Hierarchical Agents**, materializado como uma variação de **Orchestrator–Worker**:

```text
                         ┌──────────────────────┐
                         │       Web UI         │
                         └──────────┬───────────┘
                                    │ HTTP/JSON
                                    ▼
                         ┌──────────────────────┐
                         │  CoordinatorAgent    │
                         │  orquestra o fluxo   │
                         └──────────┬───────────┘
                                    │ mensagens ACL/JADE
              ┌─────────────────────┼─────────────────────┐
              ▼                     ▼                     ▼
        ┌───────────┐       ┌───────────────┐      ┌──────────────┐
        │ GitAgent  │ ────► │GitStrategist  │ ───► │CodeAnalyzer  │
        └───────────┘       │Agent          │      │Agent         │
                            └───────────────┘      └──────┬───────┘
                                                         ▼
                                                  ┌──────────────┐
                                                  │ComparatorAgent│
                                                  └──────┬───────┘
                                                         │
                                       ┌─────────────────┴─────────────────┐
                                       ▼                                   ▼
                              ┌────────────────┐                  ┌────────────────┐
                              │SeniorRiskAgent │                  │SeniorCodeAgent │
                              └────────┬───────┘                  └────────┬───────┘
                                       └─────────────────┬─────────────────┘
                                                         ▼
                                                  ┌──────────────┐
                                                  │   LLMAgent   │
                                                  └──────┬───────┘
                                                         ▼
                                                  ┌──────────────┐
                                                  │   MongoDB    │
                                                  └──────────────┘
```

O `CoordinatorAgent` controla a máquina de estados e decide qual agente deve trabalhar em seguida. Os agentes especialistas não coordenam o pipeline e o coordenador não executa regras técnicas de Git, SonarQube, comparação ou síntese.

---

## 2. Organização do repositório

```text
sma/
├── AGENTS.md                         regras obrigatórias do projeto
├── Readme.md                         instruções de implantação e uso
├── resume.md                         este documento
├── docker-compose.yml                topologia dos containers e volumes
├── codex/                            contratos arquiteturais e de dados
├── agentes_jade/
│   ├── pom.xml                       build Maven e dependências Java
│   ├── Dockerfile                    imagem da aplicação JADE
│   ├── libs/jade.jar                 runtime JADE
│   └── src/
│       ├── main/java/...             agentes, casos de uso e infraestrutura
│       ├── main/resources/public/    interface web estática
│       └── test/java/...             testes unitários e de integração
├── workers/
│   └── sonar-worker/                 serviço Flask que executa sonar-scanner
└── scripts/                          scripts auxiliares
```

### Pacotes Java

| Pacote | Responsabilidade |
|---|---|
| `br.uerj.multiagentes` | Inicialização do container JADE |
| `agentes` | Adaptadores JADE: registro, behaviours e mensagens ACL |
| `coordinator` | Orquestração, normalização HTTP e leitura agregada |
| `contracts.enums` | Vocabulário controlado do pipeline |
| `contracts.message` | DTOs/records usados nas mensagens |
| `git` | Clone, fetch, caminhos e execução de comandos |
| `strategy` | SemVer, seleção de revisões e materialização temporária |
| `analysis` | SonarQube, detecção e execução opcional de testes |
| `comparison` | Comparação progressiva de métricas |
| `senior` | Avaliações especializadas baseadas em evidências |
| `llm` | Preparação, geração, validação e persistência do relatório |
| `persistence` | Conexão, nomes de coleções e repositórios MongoDB |

---

## 3. Fluxo completo de uma execução

### 3.1 Entrada HTTP

A interface envia `POST /webhook`. O payload pode conter tanto nomes atuais quanto aliases legados:

```json
{
  "repository": "https://github.com/owner/project.git",
  "repository_url": "https://github.com/owner/project.git",
  "analysis_window": {
    "type": "versions",
    "value": 3,
    "version_preference": "major"
  },
  "versioning_strategy": "major",
  "version_count": 3,
  "granularity": "version",
  "metrics": ["bugs", "vulnerabilities"],
  "selected_metrics": ["bugs", "vulnerabilities"]
}
```

`PipelineRequestNormalizer` converte a entrada para `NormalizedPipelineCommand`, cria um UUID quando `run_id` não foi informado, normaliza URLs do GitHub e aplica valores padrão.

### 3.2 Inicialização

`CoordinatorOrchestrationService.start()`:

- cria o documento em `pipeline_runs`;
- marca `git_agent` como `running`;
- deixa os demais agentes como `pending`;
- grava logs em `agent_logs`;
- produz um `StartPipelineCommand`.

O `CoordinatorAgent` envia esse comando ao `GitAgent` usando a ontologia `START_PIPELINE`.

### 3.3 Armazenamento Git

O `GitAgent` delega a `GitRepositoryIntakeService`.

- Se o caminho ainda não contém `.git`, executa `git clone`.
- Se o repositório já existe, executa `git fetch --all --tags --prune`.
- Obtém o SHA de `HEAD` e a branch padrão.
- Persiste os metadados em `git_repositories`.
- Responde com `GIT_REPOSITORY_READY` ou `GIT_REPOSITORY_FAILED`.

Os clones persistentes ficam, por padrão, em:

```text
/data/git-repositories
```

### 3.4 Estratégia de versões e commits

Após o sucesso do Git, o coordenador envia `START_GIT_STRATEGY` ao `GitStrategistAgent`.

O fluxo interno:

```text
GitStrategyUseCase
  -> GitStrategySelectionService
     -> GitHistoryReader
     -> VersionSelectionService
  -> TemporaryRepositoryMaterializer
  -> version_selections
  -> temporary_repositories
```

As tags são interpretadas como versões SemVer estáveis. Tags inválidas e pré-releases são ignoradas.

Na estratégia `major`, é escolhida a versão mais recente de cada linha principal. Na estratégia `minor`, é escolhida a versão mais recente de cada linha `major.minor`.

Para granularidade `version`, é criado um recorte por versão. Para `commit`, os commits são limitados a uma única linha minor e a no máximo 30 itens.

As revisões recebem `version_order`, começando em zero, para garantir ordenação determinística do mais antigo para o mais recente.

Cada diretório temporário segue:

```text
yyyyMMddHHmmss_<shortSha>_<version>
```

e contém somente arquivos presentes no estado da revisão que também fazem parte do diff selecionado. Um `repo_metadata.json` registra a proveniência do recorte.

### 3.5 Análise estática e testes

Com os repositórios temporários prontos, o coordenador envia `START_CODE_ANALYSIS`.

Para cada recorte, `CodeAnalysisUseCase`:

1. monta uma chave de projeto SonarQube;
2. chama o `sonar-worker`;
3. consulta as métricas pela API do SonarQube;
4. detecta o comando de testes;
5. executa o comando somente se `TEST_EXECUTION_ENABLED=true`;
6. persiste o resultado em `code_analysis_results`.

O worker Python cria ou reutiliza o projeto no SonarQube, gera `sonar-project.properties` e executa `sonar-scanner`.

### 3.6 Comparação progressiva

Depois da análise, o coordenador envia `START_COMPARISON`.

`ProgressiveComparisonService` ordena os resultados por:

1. `version_order`;
2. `committer_date`, como fallback;
3. `commit_sha`, para desempate.

Em seguida, compara pares adjacentes:

```text
versão 1 -> versão 2
versão 2 -> versão 3
versão 3 -> versão 4
```

Para cada métrica são persistidos valor anterior, valor posterior, delta, direção desejável e classificação. Métricas como bugs usam `lower_is_better`; cobertura usa `higher_is_better`.

### 3.7 Avaliações seniores

Após as comparações, o coordenador dispara os dois agentes seniores em paralelo:

- `SeniorRiskAgent`: examina riscos técnicos, segurança, falhas e pioras relevantes;
- `SeniorCodeAgent`: examina qualidade interna, complexidade, smells, cobertura e contexto dos arquivos modificados.

Ambos usam `SeniorAssessmentUseCase`, mas injetam engines diferentes. Cada finding contém evidências com coleção, campo e valor persistido.

O `LLMAgent` só é acionado quando os dois status estão como `done`.

### 3.8 Síntese final

`LlmSynthesisUseCase` carrega:

- configuração da execução;
- seleção de versões;
- repositórios temporários;
- métricas de código;
- comparações;
- avaliações de risco e código.

O prompt proíbe conhecimento externo, números inventados, métricas não selecionadas e relações causais não sustentadas.

Quando Gemini está habilitado e configurado, `GeminiLongitudinalReportGenerator` chama a API. Caso contrário, `DeterministicLongitudinalReportGenerator` produz um relatório determinístico a partir dos dados persistidos.

`StrictReportValidator` rejeita relatórios que:

- não possuem todas as seções obrigatórias;
- mencionam métricas não selecionadas;
- introduzem números ausentes no JSON de entrada;
- estejam vazios ou indiquem dados insuficientes.

O resultado é salvo em `llm_reports`, e o coordenador finaliza `pipeline_runs` como `DONE`.

---

## 4. Agentes JADE

As classes de agente são deliberadamente finas. Elas criam dependências, registram o serviço no Directory Facilitator do JADE, anexam um `CyclicBehaviour`, desserializam mensagens e delegam ao caso de uso.

### `MainContainer`

Ponto de entrada da aplicação. Inicializa o runtime JADE, cria o container principal e instancia:

- `CoordinatorAgent`;
- `GitAgent`;
- `GitStrategistAgent`;
- `CodeAnalyzerAgent`;
- `ComparatorAgent`;
- `SeniorRiskAgent`;
- `SeniorCodeAgent`;
- `LLMAgent`.

### `CoordinatorAgent`

É o adaptador central do sistema.

Responsabilidades:

- registrar o serviço `coordinator_agent`;
- inicializar a orquestração e a leitura do pipeline;
- hospedar o servidor HTTP;
- servir os arquivos estáticos da UI;
- receber respostas ACL dos especialistas;
- encaminhar cada resultado ao `CoordinatorOrchestrationService`;
- criar e enviar a próxima mensagem do fluxo.

Endpoints:

| Método | Caminho | Função |
|---|---|---|
| `POST` | `/webhook` | Inicia uma execução |
| `GET` | `/api/pipeline-runs` | Lista execuções |
| `GET` | `/api/pipeline-runs/{run_id}` | Retorna visão agregada |
| `GET` | `/api/executions` | Alias de compatibilidade |
| `GET` | `/` e arquivos públicos | Serve a interface web |

O behaviour recebe ontologias de sucesso e falha, atualiza o estado por meio do serviço de orquestração e despacha o próximo comando.

### `GitAgent`

Registra `git_agent`, recebe `START_PIPELINE` e chama `GitRepositoryIntakeService`. Responde ao coordenador com o resultado da persistência Git.

### `GitStrategistAgent`

Registra `git_strategist_agent`, recebe `START_GIT_STRATEGY` e delega a `GitStrategyUseCase`. Retorna a lista de repositórios temporários com `REPOS_READY` ou comunica `REPOS_FAILED`.

### `CodeAnalyzerAgent`

Registra `code_analyzer_agent` e configura:

- cliente HTTP do SonarQube;
- URL do worker;
- token;
- tentativas e intervalo de leitura das métricas;
- timeout;
- detecção e execução opcional de testes.

Recebe `START_CODE_ANALYSIS` e devolve `CODE_ANALYSIS_DONE` ou `CODE_ANALYSIS_FAILED`.

### `ComparatorAgent`

Registra `comparator_agent`, recebe `START_COMPARISON`, executa a comparação progressiva e responde com `COMPARISON_DONE` ou `COMPARISON_FAILED`.

### `AbstractSeniorAgent`

Classe-base dos agentes seniores. Centraliza:

- conexão MongoDB;
- criação do `SeniorAssessmentUseCase`;
- registro no JADE;
- behaviour cíclico;
- serialização da resposta;
- encerramento de recursos.

As subclasses definem nome, tipo de análise, ontologias e engine.

### `SeniorRiskAgent`

Especializa `AbstractSeniorAgent` com:

- serviço `senior_risk_agent`;
- tipo `risk`;
- ontologias `START_SENIOR_RISK_ANALYSIS`, `SENIOR_RISK_DONE` e `SENIOR_RISK_FAILED`;
- engine `RiskAssessmentEngine`.

### `SeniorCodeAgent`

Especializa `AbstractSeniorAgent` com:

- serviço `senior_code_agent`;
- tipo `code`;
- ontologias `START_SENIOR_CODE_ANALYSIS`, `SENIOR_CODE_DONE` e `SENIOR_CODE_FAILED`;
- engine `CodeAssessmentEngine`.

### `LLMAgent`

Registra `llm_agent`, recebe `START_LLM_SYNTHESIS` e configura o gerador de relatório.

Seleciona Gemini quando `LLM_ENABLED=true`, `LLM_PROVIDER=gemini` e há `GEMINI_API_KEY`; caso contrário usa geração determinística. Responde com `LLM_REPORT_DONE` ou `LLM_REPORT_FAILED`.

---

## 5. Coordenação e estado

### `PipelineRequestNormalizer`

Transforma JSON externo em contrato interno. Aceita aliases como:

- `repository_url`, `repository`, `repo_url`;
- `selected_metrics`, `metrics`;
- estratégia no payload principal ou em `analysis_window.version_preference`.

Também remove o trecho `/tree/...` de URLs GitHub, acrescenta `.git` quando necessário e valida estratégia e granularidade.

### `CoordinatorOrchestrationService`

Implementa a máquina de estados persistente do pipeline. Seus métodos representam transições:

| Método | Transição principal |
|---|---|
| `start` | cria execução e inicia Git |
| `gitRepositoryReady` | `GIT -> STRATEGY` |
| `repositoriesReady` | `STRATEGY -> CODE_ANALYSIS` |
| `codeAnalysisDone` | `CODE_ANALYSIS -> COMPARISON` |
| `comparisonDone` | `COMPARISON -> SENIOR_*` |
| `seniorAnalysisDone` | aguarda os dois seniores e inicia `LLM` |
| `llmReportDone` | `LLM -> DONE` |
| métodos `*Failed` | estágio atual -> `FAILED` |

O serviço:

- atualiza `current_stage`;
- atualiza `agent_status`;
- registra `failure_reason` e `finished_at`;
- grava eventos do coordenador em `agent_logs`;
- define a direção esperada de cada métrica.

### `PipelineReadService`

Monta a visão usada pela UI. Busca todos os documentos associados ao `run_id` e devolve:

```text
status
git_repository
version_selection
temporary_repositories
code_analysis_results
comparison_results
senior_assessments
llm_report
logs
```

Ordena repositórios e análises por `version_order`, comparações por `comparison_order` e logs por `created_at`.

### `SeniorAnalysisDispatch`

Record auxiliar que agrupa as duas requisições criadas pelo coordenador: uma para risco e outra para código.

---

## 6. Camada Git

### `CommandRunner`

Porta de execução de processos externos. Define execução simples e execução em diretório específico.

### `ProcessCommandRunner`

Implementação com `ProcessBuilder`. Combina stdout e stderr, espera o processo terminar e retorna código de saída e texto.

### `CommandResult`

Record com `exitCode` e `output`. O método `successful()` retorna verdadeiro quando o código é zero.

### `GitRepositoryPathResolver`

Converte a URL em um caminho seguro dentro do volume persistente. Suporta URL HTTP e sintaxe SSH, sanitiza owner/projeto e impede path traversal.

Exemplo:

```text
https://github.com/owner/project.git
-> /data/git-repositories/owner_project
```

### `GitRepositoryStorageService`

Executa clone ou fetch e coleta metadados básicos:

- caminho;
- ação `clone` ou `fetch`;
- branch padrão;
- SHA de `HEAD`.

### `GitStorageOutcome`

Record interno com o resultado bem-sucedido do armazenamento.

### `GitRepositoryIntakeService`

Caso de uso do `GitAgent`. Coordena o storage, persiste `git_repositories`, escreve logs e converte exceções em `GitRepositoryResult` de falha.

---

## 7. Estratégia e repositórios temporários

### `SemanticVersion`

Representa uma tag SemVer estável com `major`, `minor` e `patch`. Faz parsing, normalização, cálculo da linha minor e comparação semântica.

### `VersionSelectionService`

Recebe tags, estratégia e quantidade. Remove tags inválidas, agrupa por linha major ou minor, escolhe a versão mais recente de cada grupo e devolve a janela selecionada em ordem crescente.

### `GitHistoryReader`

Encapsula consultas ao Git:

- lista tags;
- lê SHA, autor, e-mail e datas;
- obtém branch padrão;
- calcula arquivos modificados entre revisões;
- lista arquivos modificados por commit;
- lista commits de um intervalo;
- verifica se um arquivo existe em determinada revisão.

### `RevisionMetadata`

Record com versão, versão normalizada, SHA, autor, datas e branch.

### `SelectedRevision`

Combina `RevisionMetadata` com a lista de arquivos modificados.

### `StrategySelection`

Agrupa as revisões selecionadas e informa se houve truncamento.

### `GitStrategySelectionService`

Implementa as regras de seleção.

Para versões:

- percorre as versões em ordem;
- calcula o diff entre a versão anterior e a atual;
- produz uma revisão por tag.

Para commits:

- usa a versão mais recente da seleção como alvo;
- limita a análise a uma linha minor;
- aplica o teto de 30 commits;
- mantém ordem cronológica e desempata por SHA;
- registra se a lista foi truncada.

### `TemporaryRepositoryMaterializer`

Cria o recorte físico da revisão:

- gera o nome padronizado do diretório;
- remove recorte antigo com o mesmo nome, quando necessário;
- cria diretórios;
- extrai do Git somente os arquivos modificados ainda existentes na revisão;
- protege contra caminhos que escapem da raiz;
- escreve `repo_metadata.json`.

O record interno `MaterializedRepository` devolve ID, caminho, metadata e arquivos efetivamente materializados.

### `GitStrategyUseCase`

Orquestra seleção e materialização, atribui `version_order`, persiste:

- um documento em `version_selections`;
- um documento por recorte em `temporary_repositories`.

Também gera o `GitStrategyResult` enviado ao coordenador e registra logs.

### `GitStrategyExecutionResult`

Envelope interno com `ok`, resultado e motivo de falha.

---

## 8. Análise de código

### `SonarAnalysisClient`

Porta para qualquer implementação de análise estática. Desacopla o caso de uso da chamada HTTP concreta.

### `HttpSonarAnalysisClient`

Implementa o fluxo Sonar:

1. envia ao worker o caminho e a chave do projeto;
2. valida a resposta do scanner;
3. consulta `/api/measures/component`;
4. repete a consulta até as métricas ficarem disponíveis ou as tentativas acabarem;
5. converte valores numéricos;
6. retorna somente métricas suportadas e solicitadas.

### `TestCommandDetector`

Inspeciona arquivos conhecidos do projeto e detecta comandos como Maven, Gradle, npm, Composer/PHPUnit ou pytest. Para npm, verifica se `package.json` realmente possui script `test`.

### `DetectedTestCommand`

Record que guarda uma representação legível e a lista de argumentos executável.

### `TestExecutionService`

Detecta testes e cria um `TestExecutionResult`.

- Sem comando: registra que testes não foram detectados.
- Execução desabilitada: registra o comando, mas não o executa.
- Execução habilitada: chama `CommandRunner`, registra exit code, sucessos/erros e resumo da saída.

A saída persistida é limitada para evitar documentos excessivamente grandes.

### `TestExecutionResult`

Record com detecção, habilitação, comando, execução, contadores, código de saída e resumo.

### `CodeAnalysisUseCase`

Para cada `TemporaryRepository`:

- chama SonarQube;
- processa testes;
- cria os subdocumentos `sonarqube` e `tests`;
- copia `version_order`;
- persiste um documento em `code_analysis_results`.

Uma falha em qualquer recorte é contabilizada. O resultado global informa quantos repositórios foram analisados e quantos falharam.

### `CodeAnalysisExecutionResult`

Envelope interno com sucesso, `CodeAnalysisResult` e motivo.

---

## 9. Comparação de métricas

### `MetricComparison`

Record de uma métrica comparada:

- `from`;
- `to`;
- `delta`;
- `direction`;
- `classification`.

### `ProgressiveComparison`

Representa um par adjacente completo, incluindo índices, IDs, versões, commits, mapa de métricas e classificação geral.

### `ProgressiveComparisonService`

É o motor de comparação.

- Ordena registros de forma determinística.
- Extrai métricas simples e aninhadas, como `tests.errors`.
- Calcula `delta = to - from`.
- Classifica cada métrica considerando sua direção.
- Resume o par como `A_MELHOROU`, `B_PIOROU`, `MIXED` ou `NEUTRAL`.

### `ComparisonUseCase`

Carrega métricas e metadados temporários, executa o serviço, transforma cada comparação em documento MongoDB e persiste `comparison_order`.

Os metadados temporários são importantes para que ordenação e proveniência não dependam apenas da ordem natural retornada pelo banco.

### `ComparisonExecutionResult`

Envelope interno com status, resumo e motivo.

---

## 10. Avaliações seniores

### `SeniorAssessmentEngine`

Interface para engines de avaliação. Recebe resultados de análise, comparações e repositórios temporários e devolve findings estruturados.

### `AssessmentEvidence`

Record de evidência com:

- coleção de origem;
- campo;
- valor.

### `AssessmentFinding`

Record com título, severidade, evidências e interpretação.

### `PersistedMetricAssessmentSupport`

Base compartilhada pelas engines. Procura a pior ocorrência persistida de cada regra de métrica e cria findings somente quando existe piora comprovável.

O record interno `MetricRule` descreve caminho da métrica, título, severidade e interpretação.

### `RiskAssessmentEngine`

Aplica regras voltadas a risco, especialmente defeitos e segurança. Não inventa achados: cada conclusão nasce de um delta persistido.

### `CodeAssessmentEngine`

Aplica regras de qualidade interna, como smells, complexidade e cobertura. Também pode considerar a quantidade de arquivos modificados para fornecer contexto técnico, sem converter contexto em causalidade.

### `SeniorAssessmentUseCase`

Carrega as coleções de entrada, chama a engine, converte findings e evidências para documentos e persiste em `senior_assessments`.

Cada avaliação registra:

- `assessment_id`;
- `assessment_type`;
- agente responsável;
- coleções consultadas;
- findings;
- `unsupported_claims`, normalmente vazio;
- `created_at`.

### `SeniorAssessmentExecutionResult`

Envelope interno com sucesso, resultado e motivo.

---

## 11. Síntese por LLM

### `LongitudinalReportGenerator`

Porta de geração textual. Permite trocar o provedor sem alterar o caso de uso.

### `GeminiLongitudinalReportGenerator`

Implementa a chamada HTTP ao Gemini. Envia o prompt construído e extrai o texto da resposta do modelo.

### `DeterministicLongitudinalReportGenerator`

Fallback sem provedor externo. Ignora criatividade e produz o relatório por regras determinísticas de `PersistedReportSynthesizer`.

### `StrictLongitudinalPromptBuilder`

Constrói um prompt fechado com:

- JSON completo de evidências;
- métricas permitidas;
- regras para dados ausentes;
- proibição de números novos;
- proibição de conhecimento externo;
- linguagem causal cautelosa;
- formato obrigatório com dez seções.

### `StrictReportValidator`

Executa validação pós-geração. Confirma seções, métricas e números. Em caso de violação devolve exatamente:

```text
ERROR: INSUFFICIENT DATA
```

### `PersistedReportSynthesizer`

Agrupa findings dos dois agentes, remove duplicatas, ordena por severidade, cria resumo de evidências e explicita limitações.

Também fornece uma versão textual estrita e determinística do relatório.

### `SynthesizedReport`

Record com IDs das avaliações de entrada, relatório, evidências, limitações e claims não suportados.

### `LlmSynthesisUseCase`

É o caso de uso principal da etapa:

1. carrega todas as evidências persistidas;
2. prepara o documento de entrada;
3. sintetiza a estrutura base;
4. constrói o prompt;
5. chama o gerador;
6. valida a saída;
7. persiste `llm_reports`;
8. registra logs;
9. retorna `LlmSynthesisResult`.

### `LlmExecutionResult`

Envelope interno com sucesso, resultado e motivo.

---

## 12. Contratos de mensagem

Todos os records usam `@SerializedName` para manter JSON em `snake_case`.

| Classe | Papel |
|---|---|
| `AgentMessage<T>` | Envelope genérico com `run_id`, origem, destino, ontologia, data e payload |
| `AnalysisWindow` | Tipo, tamanho e preferência da janela |
| `NormalizedPipelineCommand` | Entrada canônica após normalização |
| `StartPipelineCommand` | Comando enviado ao Git |
| `GitRepositoryResult` | Resultado de clone/fetch |
| `StartGitStrategyCommand` | Comando de seleção/materialização |
| `GitStrategyResult` | Lista de repositórios temporários |
| `TemporaryRepository` | Identidade, caminho, versão, SHA, datas, ordem e arquivos |
| `CodeAnalysisRequest` | Recortes e métricas selecionadas |
| `CodeAnalysisResult` | Contadores da etapa de análise |
| `ComparisonRequest` | Ordenação e direções de métricas |
| `ComparisonResult` | Quantidade de comparações persistidas |
| `SeniorAnalysisRequest` | Coleções permitidas para avaliação |
| `SeniorAnalysisResult` | Tipo e coleção da avaliação |
| `LlmSynthesisRequest` | Coleções obrigatórias para síntese |
| `LlmSynthesisResult` | Coleção final e indicador de conclusão |

### Ontologias

`MessageOntology` define o protocolo:

```text
START_PIPELINE
GIT_REPOSITORY_READY / GIT_REPOSITORY_FAILED
START_GIT_STRATEGY
GIT_STRATEGY_DONE / GIT_STRATEGY_FAILED
REPOS_READY / REPOS_FAILED
START_CODE_ANALYSIS
CODE_ANALYSIS_DONE / CODE_ANALYSIS_FAILED
START_COMPARISON
COMPARISON_DONE / COMPARISON_FAILED
START_SENIOR_RISK_ANALYSIS
SENIOR_RISK_DONE / SENIOR_RISK_FAILED
START_SENIOR_CODE_ANALYSIS
SENIOR_CODE_DONE / SENIOR_CODE_FAILED
START_LLM_SYNTHESIS
LLM_REPORT_DONE / LLM_REPORT_FAILED
PIPELINE_DONE / PIPELINE_FAILED
```

### Enums

| Enum | Valores |
|---|---|
| `AgentEvent` | `RECEIVED`, `STARTED`, `DONE`, `FAILED`, `SENT` |
| `AgentStatus` | `pending`, `running`, `done`, `failed` |
| `AnalysisGranularity` | `version`, `commit` |
| `VersioningStrategy` | `major`, `minor` |
| `MetricDirection` | `lower_is_better`, `higher_is_better` |
| `PipelineStage` | `GIT`, `STRATEGY`, `CODE_ANALYSIS`, `COMPARISON`, `SENIOR_RISK`, `SENIOR_CODE`, `LLM`, `DONE`, `FAILED` |

---

## 13. Persistência MongoDB

### `MongoDatabaseProvider`

Abre e fecha o cliente MongoDB. Usa:

```text
URI_MONGO=mongodb://mongo:27017
MONGO_DB=analysis_results
```

quando as variáveis não são sobrescritas.

### `PipelineCollections`

Centraliza os nomes:

| Coleção | Conteúdo |
|---|---|
| `pipeline_runs` | Estado global da execução |
| `git_repositories` | Clone/fetch e metadados Git |
| `version_selections` | Estratégia e revisões selecionadas |
| `temporary_repositories` | Recortes físicos e proveniência |
| `code_analysis_results` | Métricas SonarQube e testes |
| `comparison_results` | Comparações progressivas |
| `senior_assessments` | Findings de risco e código |
| `llm_reports` | Relatório final e evidências |
| `agent_logs` | Auditoria de todos os agentes |

### `MongoDocumentRepository`

Base comum dos repositórios.

Fornece:

- inserção;
- busca por `run_id`;
- substituição;
- atualização parcial;
- remoção;
- consulta ao nome da coleção.

Antes de inserir, exige `run_id` e `created_at` e valida recursivamente que todos os campos usem inglês técnico em `snake_case`. Atualizações também validam cada parte de caminhos pontuados, como `agent_status.git_agent`.

### Repositórios concretos

As classes abaixo apenas associam o comportamento genérico à coleção correta:

- `PipelineRunRepository`;
- `GitRepositoryRepository`;
- `VersionSelectionRepository`;
- `TemporaryRepositoryRepository`;
- `CodeAnalysisResultRepository`;
- `ComparisonResultRepository`;
- `SeniorAssessmentRepository`;
- `LlmReportRepository`;
- `AgentLogRepository`.

Essa simplicidade é intencional: regras de negócio permanecem nos casos de uso.

---

## 14. Interface web

### `index.html`

Define uma dashboard única com:

- formulário de nova análise;
- histórico;
- status por agente;
- dados do repositório;
- versões e commits;
- repositórios temporários;
- métricas de código;
- comparações;
- avaliações seniores;
- relatório final;
- logs.

### `app.js`

Implementa a comunicação com o backend e a renderização sem framework.

- Envia payload atual e aliases legados.
- Atualiza a lista a cada sete segundos.
- Carrega o detalhe da execução selecionada.
- Renderiza métricas aninhadas.
- Escapa HTML antes de inserir dados.
- Permite copiar o relatório.

### `app.css`

Contém o layout, responsividade, estados visuais, tabelas, cards, pills de status e apresentação do relatório.

---

## 15. Worker SonarQube

### `workers/sonar-worker/worker.py`

Serviço Flask com dois endpoints:

| Método | Caminho | Função |
|---|---|---|
| `GET` | `/` | Health check |
| `POST` | `/scan` | Executa uma análise |

O worker:

1. valida `repo_path`;
2. resolve URL, token e chave do projeto;
3. cria o projeto pela API do SonarQube, tolerando projeto já existente;
4. gera `sonar-project.properties`;
5. exclui `vendor`, `node_modules` e `.git`;
6. executa `sonar-scanner`;
7. retorna código, stdout, stderr, duração e chave;
8. salva diagnóstico em `.sma/sonar/worker-last.json`.

Ele não interpreta as métricas. Essa responsabilidade continua no cliente Java.

---

## 16. Infraestrutura Docker

O `docker-compose.yml` cria:

| Serviço | Função |
|---|---|
| `jade` | Aplicação Java, agentes, HTTP e UI |
| `mongo` | Estado e resultados do pipeline |
| `postgres` | Persistência interna do SonarQube |
| `sonarqube` | Engine e API de análise estática |
| `sonar-worker` | Execução isolada do scanner |

### Volumes

| Volume | Uso |
|---|---|
| `mongo_data` | Dados MongoDB |
| `postgresql_data` | Dados PostgreSQL |
| `git_repositories` | Clones persistentes |
| `repos_temp` | Recortes temporários |
| `repos_shared` | Compatibilidade/compartilhamento |
| `sonarqube_*` | Configuração, dados, extensões e logs |

Os containers compartilham a rede `agents_net`. Health checks coordenam a subida de MongoDB, PostgreSQL, SonarQube e worker.

---

## 17. Decisões arquiteturais importantes

### Agentes finos

Os agentes conhecem JADE, não regras de negócio. Isso facilita testes unitários dos serviços sem iniciar uma plataforma multiagente.

### Estado persistente

O pipeline não depende apenas de memória. Status, logs e resultados sobrevivem a consultas posteriores e permitem auditoria por `run_id`.

### Proveniência explícita

Todo resultado mantém ligação com versão, commit, recorte e execução. `author_date` é preservada, mas a ordenação técnica usa `committer_date`.

### Ordem determinística

`version_order` e `comparison_order` evitam depender da ordem de retorno do MongoDB. Para commits, data e SHA formam critérios adicionais.

### Recortes mínimos

Os repositórios temporários contêm somente arquivos modificados. Isso reduz escopo e custo, mas significa que as métricas representam o recorte, não necessariamente todo o projeto. Essa limitação deve aparecer no relatório.

### Testes opt-in

A detecção sempre pode ocorrer, mas a execução é desabilitada por padrão. Assim, comandos arbitrários do repositório não são executados sem configuração explícita.

### Factualidade do LLM

A LLM é tratada como sintetizador, não como fonte de fatos. Prompt, validação e fallback determinístico formam três barreiras contra alucinação.

### Falha interrompe o fluxo

Falhas de etapa atualizam status, motivo e horário de término e não avançam automaticamente para o próximo especialista.

---

## 18. Testes existentes

Os testes cobrem pontos críticos:

- normalização da entrada;
- resolução segura de caminhos Git;
- clone/fetch e armazenamento;
- seleção SemVer;
- integração da estratégia;
- materialização e ordem;
- cliente HTTP Sonar;
- detecção e execução de testes;
- comparação progressiva;
- engines de risco e código;
- contratos das coleções;
- validação de documentos MongoDB;
- sintetizador persistido;
- prompt longitudinal;
- validador estrito do relatório.

Os comandos padrão de verificação são:

```bash
cd agentes_jade && mvn test
cd agentes_jade && mvn package
git diff --check
```

---

## 19. Guia rápido para evolução

Ao adicionar uma nova etapa:

1. defina ontologias e contratos;
2. crie uma coleção ou amplie um contrato existente, mantendo `snake_case`;
3. implemente a regra em serviço/caso de uso;
4. deixe a classe de agente apenas adaptar JADE;
5. adicione transições ao `CoordinatorOrchestrationService`;
6. grave status e logs;
7. exponha os dados via `PipelineReadService`;
8. atualize a UI sem quebrar endpoints;
9. crie testes;
10. execute as verificações obrigatórias.

Ao adicionar uma métrica:

1. inclua-a na UI e no payload;
2. confirme suporte no `HttpSonarAnalysisClient`;
3. defina sua `MetricDirection`;
4. garanta leitura e persistência;
5. adicione regras seniores apenas se houver interpretação objetiva;
6. inclua-a no conjunto permitido pelo validador do relatório.

Ao adicionar um provedor de LLM:

1. implemente `LongitudinalReportGenerator`;
2. mantenha o mesmo prompt estrito;
3. preserve `StrictReportValidator`;
4. não permita que o provedor leia fontes externas;
5. mantenha o fallback determinístico.

---

## 20. Resumo final

O sistema separa claramente:

```text
Transporte e ciclo de vida       -> agentes JADE
Orquestração                     -> CoordinatorOrchestrationService
Regras de negócio                -> use cases e services
Integrações externas             -> Git, HTTP Sonar, Gemini, processos
Persistência e auditoria         -> MongoDB repositories
Apresentação                     -> HTTP embutido + UI estática
```

O `run_id` é a chave transversal de toda a arquitetura. Ele conecta mensagens, estado, logs, revisões, métricas, comparações, avaliações e relatório final. Essa rastreabilidade, combinada à separação entre coordenação e especialização, é o principal mecanismo de consistência do projeto.
