package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.contracts.message.NormalizedPipelineCommand;
import br.uerj.multiagentes.contracts.message.StartPipelineCommand;
import br.uerj.multiagentes.contracts.message.StartGitStrategyCommand;
import br.uerj.multiagentes.contracts.message.CodeAnalysisRequest;
import br.uerj.multiagentes.contracts.message.GitStrategyResult;
import br.uerj.multiagentes.contracts.message.ComparisonRequest;
import br.uerj.multiagentes.contracts.message.SeniorAnalysisRequest;
import br.uerj.multiagentes.coordinator.SeniorAnalysisDispatch;
import br.uerj.multiagentes.contracts.message.LlmSynthesisRequest;
import br.uerj.multiagentes.coordinator.CoordinatorOrchestrationService;
import br.uerj.multiagentes.coordinator.PipelineRequestNormalizer;
import br.uerj.multiagentes.coordinator.PipelineReadService;
import br.uerj.multiagentes.persistence.MongoDatabaseProvider;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.PipelineRunRepository;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.domain.DFService;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;
import jade.lang.acl.ACLMessage;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.io.InputStream;
import java.time.Clock;
import java.util.concurrent.Executors;
import org.bson.Document;

public final class CoordinatorAgent extends Agent {
    private static final String COORDINATOR_SERVICE = "coordinator_agent";
    private static final String GIT_AGENT = "git_agent";
    private static final String GIT_STRATEGIST_AGENT = "git_strategist_agent";
    private static final String CODE_ANALYZER_AGENT = "code_analyzer_agent";
    private static final String COMPARATOR_AGENT = "comparator_agent";
    private static final String SENIOR_RISK_AGENT = "senior_risk_agent";
    private static final String SENIOR_CODE_AGENT = "senior_code_agent";
    private static final String LLM_AGENT = "llm_agent";

    private final Gson gson = new Gson();
    private final PipelineRequestNormalizer normalizer = new PipelineRequestNormalizer();

    private MongoDatabaseProvider databaseProvider;
    private CoordinatorOrchestrationService orchestration;
    private PipelineReadService pipelineReadService;
    private HttpServer httpServer;

    @Override
    protected void setup() {
        databaseProvider = new MongoDatabaseProvider();
        orchestration = new CoordinatorOrchestrationService(
                new PipelineRunRepository(databaseProvider.database()),
                new AgentLogRepository(databaseProvider.database()),
                Clock.systemUTC());
        pipelineReadService = new PipelineReadService(databaseProvider.database());
        registerService();
        startHttpServer();
        addBehaviour(new GitResultBehaviour());
    }

    @Override
    protected void takeDown() {
        if (httpServer != null) {
            httpServer.stop(0);
        }
        try {
            DFService.deregister(this);
        } catch (Exception ignored) {
        }
        if (databaseProvider != null) {
            databaseProvider.close();
        }
    }

    private void registerService() {
        DFAgentDescription description = new DFAgentDescription();
        description.setName(getAID());
        ServiceDescription service = new ServiceDescription();
        service.setType(COORDINATOR_SERVICE);
        service.setName(COORDINATOR_SERVICE);
        description.addServices(service);
        try {
            DFService.register(this, description);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not register CoordinatorAgent", exception);
        }
    }

    private void startHttpServer() {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT_WEBHOOK", "8080"));
        try {
            httpServer = HttpServer.create(new InetSocketAddress(port), 0);
            httpServer.createContext("/webhook", this::handleWebhook);
            httpServer.createContext("/api/pipeline-runs", this::handlePipelineRuns);
            httpServer.createContext("/api/executions", this::handlePipelineRuns);
            httpServer.createContext("/", this::handleStatic);
            httpServer.setExecutor(Executors.newCachedThreadPool());
            httpServer.start();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start coordinator HTTP server", exception);
        }
    }

    private void handlePipelineRuns(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 204, "");
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, new Document("error", "method_not_allowed").toJson());
            return;
        }
        String basePath = exchange.getRequestURI().getPath().startsWith("/api/executions")
                ? "/api/executions"
                : "/api/pipeline-runs";
        String suffix = exchange.getRequestURI().getPath().substring(basePath.length());
        if (suffix.isBlank() || "/".equals(suffix)) {
            sendJson(exchange, 200, gson.toJson(pipelineReadService.listRuns()));
            return;
        }
        String runId = java.net.URLDecoder.decode(
                suffix.replaceFirst("^/", ""),
                StandardCharsets.UTF_8);
        Document details = pipelineReadService.details(runId);
        sendJson(exchange, details == null ? 404 : 200,
                details == null
                        ? new Document("error", "run_not_found").toJson()
                        : details.toJson());
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, new Document("error", "method_not_allowed").toJson());
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String resource = switch (path) {
            case "/", "/index.html" -> "/public/index.html";
            case "/app.css" -> "/public/app.css";
            case "/app.js" -> "/public/app.js";
            default -> null;
        };
        if (resource == null) {
            sendJson(exchange, 404, new Document("error", "not_found").toJson());
            return;
        }
        try (InputStream input = CoordinatorAgent.class.getResourceAsStream(resource)) {
            if (input == null) {
                sendJson(exchange, 404, new Document("error", "not_found").toJson());
                return;
            }
            byte[] body = input.readAllBytes();
            String contentType = resource.endsWith(".css")
                    ? "text/css; charset=utf-8"
                    : resource.endsWith(".js")
                            ? "application/javascript; charset=utf-8"
                            : "text/html; charset=utf-8";
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        }
    }

    private void handleWebhook(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 204, "");
            return;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, new Document("error", "method_not_allowed").toJson());
            return;
        }

        try {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            NormalizedPipelineCommand normalized = normalizer.normalize(body);
            StartPipelineCommand command = orchestration.start(normalized);
            sendToGit(command);
            sendJson(exchange, 202, new Document("run_id", command.runId())
                    .append("status", "accepted")
                    .toJson());
        } catch (Exception exception) {
            sendJson(exchange, 400, new Document("error", safeMessage(exception)).toJson());
        }
    }

    private void sendToGit(StartPipelineCommand command) {
        ACLMessage message = new ACLMessage(ACLMessage.REQUEST);
        message.addReceiver(new AID(GIT_AGENT, AID.ISLOCALNAME));
        message.setOntology(MessageOntology.START_PIPELINE.name());
        Document payload = Document.parse(gson.toJson(command));
        payload.append("source_agent", COORDINATOR_SERVICE);
        payload.append("target_agent", GIT_AGENT);
        message.setContent(payload.toJson());
        send(message);
    }

    private void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "POST, OPTIONS");
        exchange.sendResponseHeaders(status, status == 204 ? -1 : response.length);
        if (status != 204) {
            exchange.getResponseBody().write(response);
        }
        exchange.close();
    }

    private String safeMessage(Exception exception) {
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    private final class GitResultBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage message = receive();
            if (message == null) {
                block();
                return;
            }
            String ontology = message.getOntology();
            if (!MessageOntology.GIT_REPOSITORY_READY.name().equals(ontology)
                    && !MessageOntology.GIT_REPOSITORY_FAILED.name().equals(ontology)
                    && !MessageOntology.REPOS_READY.name().equals(ontology)
                    && !MessageOntology.REPOS_FAILED.name().equals(ontology)
                    && !MessageOntology.CODE_ANALYSIS_DONE.name().equals(ontology)
                    && !MessageOntology.CODE_ANALYSIS_FAILED.name().equals(ontology)
                    && !MessageOntology.COMPARISON_DONE.name().equals(ontology)
                    && !MessageOntology.COMPARISON_FAILED.name().equals(ontology)
                    && !MessageOntology.SENIOR_RISK_DONE.name().equals(ontology)
                    && !MessageOntology.SENIOR_RISK_FAILED.name().equals(ontology)
                    && !MessageOntology.SENIOR_CODE_DONE.name().equals(ontology)
                    && !MessageOntology.SENIOR_CODE_FAILED.name().equals(ontology)
                    && !MessageOntology.LLM_REPORT_DONE.name().equals(ontology)
                    && !MessageOntology.LLM_REPORT_FAILED.name().equals(ontology)) {
                return;
            }

            try {
                Document payload = Document.parse(message.getContent());
                String runId = payload.getString("run_id");
                if (MessageOntology.GIT_REPOSITORY_READY.name().equals(ontology)) {
                    sendToGitStrategist(orchestration.gitRepositoryReady(runId, payload));
                } else if (MessageOntology.GIT_REPOSITORY_FAILED.name().equals(ontology)) {
                    orchestration.gitRepositoryFailed(
                            runId,
                            payload.getString("reason"),
                            payload);
                } else if (MessageOntology.REPOS_READY.name().equals(ontology)) {
                    GitStrategyResult result = gson.fromJson(
                            message.getContent(),
                            GitStrategyResult.class);
                    sendToCodeAnalyzer(new CodeAnalysisRequest(
                            runId,
                            result.temporaryRepositories(),
                            orchestration.repositoriesReady(runId, payload)));
                } else if (MessageOntology.REPOS_FAILED.name().equals(ontology)) {
                    orchestration.repositoriesFailed(
                            runId,
                            payload.getString("reason"),
                            payload);
                } else if (MessageOntology.CODE_ANALYSIS_DONE.name().equals(ontology)) {
                    sendToComparator(orchestration.codeAnalysisDone(runId, payload));
                } else if (MessageOntology.CODE_ANALYSIS_FAILED.name().equals(ontology)) {
                    orchestration.codeAnalysisFailed(
                            runId,
                            payload.getString("reason"),
                            payload);
                } else if (MessageOntology.COMPARISON_DONE.name().equals(ontology)) {
                    sendToSeniorAgents(orchestration.comparisonDone(runId, payload));
                } else if (MessageOntology.COMPARISON_FAILED.name().equals(ontology)) {
                    orchestration.comparisonFailed(
                            runId,
                            payload.getString("reason"),
                            payload);
                } else if (MessageOntology.SENIOR_RISK_DONE.name().equals(ontology)) {
                    sendToLlmIfReady(orchestration.seniorAnalysisDone(runId, "risk", payload));
                } else if (MessageOntology.SENIOR_CODE_DONE.name().equals(ontology)) {
                    sendToLlmIfReady(orchestration.seniorAnalysisDone(runId, "code", payload));
                } else if (MessageOntology.SENIOR_RISK_FAILED.name().equals(ontology)) {
                    orchestration.seniorAnalysisFailed(
                            runId, "risk", payload.getString("reason"), payload);
                } else if (MessageOntology.SENIOR_CODE_FAILED.name().equals(ontology)) {
                    orchestration.seniorAnalysisFailed(
                            runId, "code", payload.getString("reason"), payload);
                } else if (MessageOntology.LLM_REPORT_DONE.name().equals(ontology)) {
                    orchestration.llmReportDone(runId, payload);
                } else {
                    orchestration.llmReportFailed(
                            runId, payload.getString("reason"), payload);
                }
            } catch (Exception exception) {
                System.err.println("[CoordinatorAgent] Invalid GitAgent response: " + safeMessage(exception));
            }
        }
    }

    private void sendToGitStrategist(StartGitStrategyCommand command) {
        ACLMessage message = new ACLMessage(ACLMessage.REQUEST);
        message.addReceiver(new AID(GIT_STRATEGIST_AGENT, AID.ISLOCALNAME));
        message.setOntology(MessageOntology.START_GIT_STRATEGY.name());
        Document payload = Document.parse(gson.toJson(command));
        payload.append("source_agent", COORDINATOR_SERVICE);
        payload.append("target_agent", GIT_STRATEGIST_AGENT);
        message.setContent(payload.toJson());
        send(message);
    }

    private void sendToCodeAnalyzer(CodeAnalysisRequest request) {
        ACLMessage message = new ACLMessage(ACLMessage.REQUEST);
        message.addReceiver(new AID(CODE_ANALYZER_AGENT, AID.ISLOCALNAME));
        message.setOntology(MessageOntology.START_CODE_ANALYSIS.name());
        Document payload = Document.parse(gson.toJson(request));
        payload.append("source_agent", COORDINATOR_SERVICE);
        payload.append("target_agent", CODE_ANALYZER_AGENT);
        message.setContent(payload.toJson());
        send(message);
    }

    private void sendToComparator(ComparisonRequest request) {
        ACLMessage message = new ACLMessage(ACLMessage.REQUEST);
        message.addReceiver(new AID(COMPARATOR_AGENT, AID.ISLOCALNAME));
        message.setOntology(MessageOntology.START_COMPARISON.name());
        Document payload = Document.parse(gson.toJson(request));
        payload.append("source_agent", COORDINATOR_SERVICE);
        payload.append("target_agent", COMPARATOR_AGENT);
        message.setContent(payload.toJson());
        send(message);
    }

    private void sendToSeniorAgents(SeniorAnalysisDispatch dispatch) {
        sendSeniorRequest(
                SENIOR_RISK_AGENT,
                MessageOntology.START_SENIOR_RISK_ANALYSIS,
                dispatch.riskRequest());
        sendSeniorRequest(
                SENIOR_CODE_AGENT,
                MessageOntology.START_SENIOR_CODE_ANALYSIS,
                dispatch.codeRequest());
    }

    private void sendSeniorRequest(
            String targetAgent,
            MessageOntology ontology,
            SeniorAnalysisRequest request) {
        ACLMessage message = new ACLMessage(ACLMessage.REQUEST);
        message.addReceiver(new AID(targetAgent, AID.ISLOCALNAME));
        message.setOntology(ontology.name());
        Document payload = Document.parse(gson.toJson(request));
        payload.append("source_agent", COORDINATOR_SERVICE);
        payload.append("target_agent", targetAgent);
        message.setContent(payload.toJson());
        send(message);
    }

    private void sendToLlmIfReady(LlmSynthesisRequest request) {
        if (request == null) {
            return;
        }
        ACLMessage message = new ACLMessage(ACLMessage.REQUEST);
        message.addReceiver(new AID(LLM_AGENT, AID.ISLOCALNAME));
        message.setOntology(MessageOntology.START_LLM_SYNTHESIS.name());
        Document payload = Document.parse(gson.toJson(request));
        payload.append("source_agent", COORDINATOR_SERVICE);
        payload.append("target_agent", LLM_AGENT);
        message.setContent(payload.toJson());
        send(message);
    }
}
