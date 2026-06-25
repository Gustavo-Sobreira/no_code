package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.analysis.CodeAnalysisExecutionResult;
import br.uerj.multiagentes.analysis.CodeAnalysisUseCase;
import br.uerj.multiagentes.analysis.HttpSonarAnalysisClient;
import br.uerj.multiagentes.analysis.TestCommandDetector;
import br.uerj.multiagentes.analysis.TestExecutionService;
import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.contracts.message.CodeAnalysisRequest;
import br.uerj.multiagentes.git.ProcessCommandRunner;
import br.uerj.multiagentes.persistence.MongoDatabaseProvider;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import com.google.gson.Gson;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.domain.DFService;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;
import jade.lang.acl.ACLMessage;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import org.bson.Document;

public final class CodeAnalyzerAgent extends Agent {
    private static final String SERVICE_NAME = "code_analyzer_agent";
    private static final String COORDINATOR_AGENT = "coordinator_agent";

    private final Gson gson = new Gson();
    private MongoDatabaseProvider databaseProvider;
    private CodeAnalysisUseCase useCase;

    @Override
    protected void setup() {
        databaseProvider = new MongoDatabaseProvider();
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .build();
        useCase = new CodeAnalysisUseCase(
                new HttpSonarAnalysisClient(
                        httpClient,
                        System.getenv().getOrDefault("SONAR_WORKER_URL", "http://sonar-worker:9100/scan"),
                        System.getenv().getOrDefault("URL_SONAR", "http://sonarqube:9000"),
                        System.getenv().getOrDefault("SONAR_TOKEN", ""),
                        integerEnvironment("SONAR_METRICS_MAX_ATTEMPTS", 20),
                        longEnvironment("SONAR_METRICS_RETRY_DELAY_MS", 3000),
                        Duration.ofSeconds(longEnvironment("SONAR_WORKER_TIMEOUT_SECONDS", 3000))),
                new TestExecutionService(
                        new TestCommandDetector(),
                        new ProcessCommandRunner(),
                        Boolean.parseBoolean(System.getenv().getOrDefault(
                                "TEST_EXECUTION_ENABLED",
                                "false"))),
                new CodeAnalysisResultRepository(databaseProvider.database()),
                new AgentLogRepository(databaseProvider.database()),
                Clock.systemUTC());
        registerService();
        addBehaviour(new CodeAnalysisBehaviour());
    }

    @Override
    protected void takeDown() {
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
        service.setType(SERVICE_NAME);
        service.setName(SERVICE_NAME);
        description.addServices(service);
        try {
            DFService.register(this, description);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not register CodeAnalyzerAgent", exception);
        }
    }

    private void respond(CodeAnalysisExecutionResult execution, String runId) {
        ACLMessage response = new ACLMessage(ACLMessage.INFORM);
        response.addReceiver(new AID(COORDINATOR_AGENT, AID.ISLOCALNAME));
        response.setOntology(execution.ok()
                ? MessageOntology.CODE_ANALYSIS_DONE.name()
                : MessageOntology.CODE_ANALYSIS_FAILED.name());
        Document payload = execution.result() == null
                ? new Document("run_id", runId)
                : Document.parse(gson.toJson(execution.result()));
        if (!execution.ok()) {
            payload.append("reason", execution.reason());
        }
        payload.append("source_agent", SERVICE_NAME);
        payload.append("target_agent", COORDINATOR_AGENT);
        response.setContent(payload.toJson());
        send(response);
    }

    private int integerEnvironment(String name, int fallback) {
        return Integer.parseInt(System.getenv().getOrDefault(name, Integer.toString(fallback)));
    }

    private long longEnvironment(String name, long fallback) {
        return Long.parseLong(System.getenv().getOrDefault(name, Long.toString(fallback)));
    }

    private final class CodeAnalysisBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage message = receive();
            if (message == null) {
                block();
                return;
            }
            if (!MessageOntology.START_CODE_ANALYSIS.name().equals(message.getOntology())) {
                return;
            }
            CodeAnalysisRequest request = gson.fromJson(message.getContent(), CodeAnalysisRequest.class);
            respond(useCase.execute(request), request.runId());
        }
    }
}
