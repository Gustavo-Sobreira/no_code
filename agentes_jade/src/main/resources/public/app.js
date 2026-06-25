const state = { runs: [], selectedRunId: "", detail: null };
const $ = (id) => document.getElementById(id);

document.addEventListener("DOMContentLoaded", () => {
  $("startForm").addEventListener("submit", startAnalysis);
  $("refreshButton").addEventListener("click", refreshRuns);
  $("copyReport").addEventListener("click", copyReport);
  refreshRuns();
  setInterval(refreshRuns, 7000);
});

async function startAnalysis(event) {
  event.preventDefault();
  const repository = $("repository").value.trim();
  const strategy = $("versioningStrategy").value;
  const versionCount = Number($("versionCount").value);
  const granularity = $("granularity").value;
  const metrics = [...document.querySelectorAll('input[name="metrics"]:checked')]
    .map((input) => input.value);

  // Keep legacy aliases while also sending the normalized fields.
  const payload = {
    repository,
    repository_url: repository,
    analysis_window: {
      type: "versions",
      value: versionCount,
      version_preference: strategy
    },
    versioning_strategy: strategy,
    version_count: versionCount,
    granularity,
    metrics,
    selected_metrics: metrics
  };

  try {
    setError("");
    const response = await fetch("/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    const body = await response.json();
    if (!response.ok) throw new Error(body.error || `HTTP ${response.status}`);
    state.selectedRunId = body.run_id;
    await refreshRuns();
  } catch (error) {
    setError(error.message || "Falha ao iniciar análise");
  }
}

async function refreshRuns() {
  try {
    const response = await fetch("/api/pipeline-runs");
    if (!response.ok) throw new Error(`HTTP ${response.status}`);
    state.runs = await response.json();
    if (!state.selectedRunId && state.runs.length) {
      state.selectedRunId = state.runs[0].run_id;
    }
    renderRunList();
    if (state.selectedRunId) await loadRun(state.selectedRunId);
    else renderEmptyDashboard();
  } catch (error) {
    setError(`Não foi possível carregar execuções: ${error.message}`);
  }
}

async function loadRun(runId) {
  const response = await fetch(`/api/pipeline-runs/${encodeURIComponent(runId)}`);
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  state.detail = await response.json();
  renderDashboard();
}

function renderRunList() {
  const list = $("executionList");
  if (!state.runs.length) {
    list.innerHTML = empty("Nenhuma execução. Inicie uma análise acima.");
    return;
  }
  list.innerHTML = state.runs.map((run) => `
    <button class="project-row ${run.run_id === state.selectedRunId ? "active" : ""}"
            type="button" data-run-id="${escapeHtml(run.run_id)}">
      <div>
        <strong>${escapeHtml(shortId(run.run_id))} · ${escapeHtml(run.current_stage || "GIT")}</strong>
        <span>${escapeHtml(repositoryName(run.repository_url))} · ${escapeHtml(formatDate(run.updated_at || run.created_at))}</span>
      </div>
      <span class="status-pill ${run.failed ? "failed" : statusClass(run.current_stage)}">${escapeHtml(run.failed ? "failed" : run.current_stage || "pending")}</span>
    </button>
  `).join("");
  list.querySelectorAll("[data-run-id]").forEach((button) => {
    button.addEventListener("click", async () => {
      state.selectedRunId = button.dataset.runId;
      renderRunList();
      await loadRun(state.selectedRunId);
    });
  });
}

function renderDashboard() {
  const detail = state.detail || {};
  const status = detail.status || {};
  $("runSummary").textContent = `${shortId(status.run_id)} · ${status.current_stage || "GIT"} · ${repositoryName(status.repository_url)}`;
  if (status.failed) setError(status.failure_reason || "Execução encerrada com falha.");
  else setError("");

  renderAgents(status.agent_status || {});
  renderRepository(status, detail.git_repository || {});
  renderVersionSelection(detail.version_selection || {});
  renderTemporaryRepositories(detail.temporary_repositories || []);
  renderCodeAnalysis(detail.code_analysis_results || []);
  renderComparisons(detail.comparison_results || []);
  renderSeniorAssessments(detail.senior_assessments || []);
  renderFinalReport(detail.llm_report || {});
  renderLogs(detail.logs || []);
}

function renderAgents(statuses) {
  const agents = [
    ["GitAgent", "git_agent"],
    ["GitStrategistAgent", "git_strategist_agent"],
    ["CodeAnalyzerAgent", "code_analyzer_agent"],
    ["ComparatorAgent", "comparator_agent"],
    ["SeniorRiskAgent", "senior_risk_agent"],
    ["SeniorCodeAgent", "senior_code_agent"],
    ["LLMAgent", "llm_agent"]
  ];
  $("agentStatusList").innerHTML = agents.map(([label, key]) => {
    const value = statuses[key] || "pending";
    return `<div class="agent-status-row"><strong>${label}</strong><span class="status-pill ${statusClass(value)}">${escapeHtml(value)}</span></div>`;
  }).join("");
}

function renderRepository(status, repository) {
  const rows = [
    ["repository_url", status.repository_url],
    ["repository_path", repository.repository_path],
    ["storage_action", repository.storage_action],
    ["versioning_strategy", status.versioning_strategy],
    ["version_count", status.version_count],
    ["granularity", status.granularity]
  ];
  $("repositoryInfo").innerHTML = rows.map(([key, value]) => `
    <div><span>${escapeHtml(key)}</span><strong>${escapeHtml(value ?? "Não disponível")}</strong></div>
  `).join("");
}

function renderVersionSelection(selection) {
  const rows = selection.selected_versions || [];
  $("versionSelection").innerHTML = rows.length ? table(
    ["Versão", "Commit", "SHA curto", "Data autor", "Data committer", "Truncado"],
    rows.map((row) => [
      row.version, row.commit_sha, row.short_sha,
      formatDate(row.author_date), formatDate(row.committer_date),
      selection.truncated ? "sim" : "não"
    ])
  ) : empty("A seleção de versões ainda não foi persistida.");
}

function renderTemporaryRepositories(rows) {
  $("temporaryRepositories").innerHTML = rows.length ? table(
    ["Versão", "Commit", "Arquivos", "Caminho", "Metadata"],
    rows.map((row) => [
      row.version, shortId(row.commit_sha),
      (row.changed_files || []).length,
      row.temporary_repository_path, row.metadata_file
    ])
  ) : empty("Nenhum repositório temporário disponível.");
}

function renderCodeAnalysis(rows) {
  $("codeAnalysisResults").innerHTML = rows.length ? table(
    ["Versão", "Commit", "Bugs", "Vulnerabilidades", "Hotspots", "Smells", "Complexidade", "Cobertura", "Testes"],
    rows.map((row) => {
      const sonar = row.sonarqube || {};
      const tests = row.tests || {};
      return [
        row.version, shortId(row.commit_sha), sonar.bugs, sonar.vulnerabilities,
        sonar.security_hotspots, sonar.code_smells, sonar.complexity, sonar.coverage,
        `detectado=${yesNo(tests.detected)} · habilitado=${yesNo(tests.enabled)} · executado=${yesNo(tests.executed)} · ok=${tests.successes ?? 0} · erros=${tests.errors ?? 0}`
      ];
    })
  ) : empty("A análise de código ainda não produziu resultados.");
}

function renderComparisons(rows) {
  if (!rows.length) {
    $("comparisonResults").innerHTML = empty("Nenhuma comparação progressiva disponível.");
    return;
  }
  $("comparisonResults").innerHTML = rows.map((row) => `
    <section class="comparison-card">
      <header><strong>${escapeHtml(row.from_version)} → ${escapeHtml(row.to_version)}</strong><span class="status-pill">${escapeHtml(row.overall_classification)}</span></header>
      ${renderMetricTree(row.metrics || {})}
    </section>
  `).join("");
}

function renderMetricTree(metrics, prefix = "") {
  const rows = [];
  Object.entries(metrics).forEach(([key, value]) => {
    const path = prefix ? `${prefix}.${key}` : key;
    if (value && typeof value === "object" && Object.prototype.hasOwnProperty.call(value, "delta")) {
      rows.push([path, value.from, value.to, value.delta, value.classification]);
    } else if (value && typeof value === "object") {
      const nested = renderMetricTreeRows(value, path);
      rows.push(...nested);
    }
  });
  return table(["Métrica", "Antes", "Depois", "Delta", "Classificação"], rows);
}

function renderMetricTreeRows(metrics, prefix) {
  const rows = [];
  Object.entries(metrics).forEach(([key, value]) => {
    const path = `${prefix}.${key}`;
    if (value && typeof value === "object" && Object.prototype.hasOwnProperty.call(value, "delta")) {
      rows.push([path, value.from, value.to, value.delta, value.classification]);
    } else if (value && typeof value === "object") {
      rows.push(...renderMetricTreeRows(value, path));
    }
  });
  return rows;
}

function renderSeniorAssessments(assessments) {
  const byType = Object.fromEntries(assessments.map((item) => [item.assessment_type, item]));
  $("seniorAssessments").innerHTML = ["risk", "code"].map((type) => {
    const assessment = byType[type];
    if (!assessment) return `<section class="assessment-card"><h3>${type === "risk" ? "SeniorRiskAgent" : "SeniorCodeAgent"}</h3>${empty("Aguardando avaliação.")}</section>`;
    const findings = assessment.findings || [];
    return `
      <section class="assessment-card">
        <h3>${type === "risk" ? "SeniorRiskAgent" : "SeniorCodeAgent"}</h3>
        ${findings.length ? findings.map(renderFinding).join("") : empty("Nenhum agravamento suportado foi identificado.")}
      </section>
    `;
  }).join("");
}

function renderFinding(finding) {
  return `
    <article class="finding">
      <header><strong>${escapeHtml(finding.title)}</strong><span class="status-pill severity-${escapeHtml(finding.severity)}">${escapeHtml(finding.severity)}</span></header>
      <p>${escapeHtml(finding.interpretation)}</p>
      <ul>${(finding.evidence || []).map((evidence) => `
        <li><code>${escapeHtml(evidence.collection)}.${escapeHtml(evidence.field)}</code> = ${escapeHtml(stringify(evidence.value))}</li>
      `).join("")}</ul>
    </article>
  `;
}

function renderFinalReport(report) {
  if (!report.report) {
    $("finalReport").innerHTML = empty("O relatório final ainda não está disponível.");
    return;
  }
  $("finalReport").innerHTML = `
    <pre id="reportText">${escapeHtml(report.report)}</pre>
    <h3>Evidências</h3>
    <ul>${(report.evidence_summary || []).map((item) => `<li><code>${escapeHtml(item.source_collection)}.${escapeHtml(item.source_field)}</code> = ${escapeHtml(stringify(item.value))}</li>`).join("") || "<li>Nenhuma.</li>"}</ul>
    <h3>Limitações</h3>
    <ul>${(report.limitations || []).map((item) => `<li>${escapeHtml(item)}</li>`).join("") || "<li>Nenhuma.</li>"}</ul>
    <h3>Unsupported claims</h3>
    <p>${(report.unsupported_claims || []).length ? escapeHtml(report.unsupported_claims.join(", ")) : "Nenhuma."}</p>
  `;
}

function renderLogs(logs) {
  $("logStream").innerHTML = logs.length ? logs.map((log) => `
    <div class="log-line"><time>${escapeHtml(formatDate(log.created_at))}</time><strong>${escapeHtml(log.agent)}</strong><span>${escapeHtml(log.event)} · ${escapeHtml(log.ontology)}</span><small>${escapeHtml(log.message || "")}</small></div>
  `).join("") : empty("Nenhum log disponível.");
}

function renderEmptyDashboard() {
  ["agentStatusList", "repositoryInfo", "versionSelection", "temporaryRepositories",
    "codeAnalysisResults", "comparisonResults", "seniorAssessments", "finalReport", "logStream"]
    .forEach((id) => { $(id).innerHTML = empty("Nenhuma execução selecionada."); });
}

async function copyReport() {
  const text = $("reportText")?.textContent || "";
  if (text) await navigator.clipboard.writeText(text);
}

function table(headers, rows) {
  return `<table><thead><tr>${headers.map((header) => `<th>${escapeHtml(header)}</th>`).join("")}</tr></thead><tbody>${rows.map((row) => `<tr>${row.map((value) => `<td>${escapeHtml(value ?? "—")}</td>`).join("")}</tr>`).join("")}</tbody></table>`;
}

function empty(message) { return `<div class="empty-state">${escapeHtml(message)}</div>`; }
function yesNo(value) { return value ? "sim" : "não"; }
function shortId(value) { return value ? String(value).slice(0, 8) : "—"; }
function repositoryName(url) { return String(url || "Repositório").replace(/\.git$/, "").split("/").pop(); }
function stringify(value) { return typeof value === "object" ? JSON.stringify(value) : String(value ?? "—"); }
function statusClass(value) { return String(value || "").toLowerCase().replace(/[^a-z_]/g, "-"); }
function formatDate(value) { return value ? new Date(value).toLocaleString("pt-BR") : "—"; }
function setError(message) { $("errorBanner").textContent = message; $("errorBanner").classList.toggle("hidden", !message); }
function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (char) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#039;"
  })[char]);
}
