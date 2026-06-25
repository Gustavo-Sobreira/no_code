package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.contracts.message.LlmSynthesisRequest;
import br.uerj.multiagentes.llm.LlmExecutionResult;
import br.uerj.multiagentes.llm.LlmSynthesisUseCase;
import br.uerj.multiagentes.llm.PersistedReportSynthesizer;
import br.uerj.multiagentes.llm.StrictLongitudinalPromptBuilder;
import br.uerj.multiagentes.llm.StrictReportValidator;
import br.uerj.multiagentes.llm.LongitudinalReportGenerator;
import br.uerj.multiagentes.llm.DeterministicLongitudinalReportGenerator;
import br.uerj.multiagentes.llm.GeminiLongitudinalReportGenerator;
import br.uerj.multiagentes.persistence.MongoDatabaseProvider;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import br.uerj.multiagentes.persistence.repository.ComparisonResultRepository;
import br.uerj.multiagentes.persistence.repository.LlmReportRepository;
import br.uerj.multiagentes.persistence.repository.SeniorAssessmentRepository;
import br.uerj.multiagentes.persistence.repository.PipelineRunRepository;
import br.uerj.multiagentes.persistence.repository.VersionSelectionRepository;
import br.uerj.multiagentes.persistence.repository.TemporaryRepositoryRepository;
import com.google.gson.Gson;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.domain.DFService;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;
import jade.lang.acl.ACLMessage;
import java.time.Clock;
import java.net.http.HttpClient;
import org.bson.Document;

public final class LLMAgent extends Agent {
    private static final String SERVICE_NAME = "llm_agent";
    private static final String COORDINATOR_AGENT = "coordinator_agent";

    private final Gson gson = new Gson();
    private MongoDatabaseProvider databaseProvider;
    private LlmSynthesisUseCase useCase;

    @Override
    protected void setup() {
        databaseProvider = new MongoDatabaseProvider();
        PersistedReportSynthesizer synthesizer = new PersistedReportSynthesizer();
        LongitudinalReportGenerator generator = reportGenerator(synthesizer);
        useCase = new LlmSynthesisUseCase(
                synthesizer,
                new StrictLongitudinalPromptBuilder(),
                generator,
                new StrictReportValidator(),
                new SeniorAssessmentRepository(databaseProvider.database()),
                new CodeAnalysisResultRepository(databaseProvider.database()),
                new ComparisonResultRepository(databaseProvider.database()),
                new LlmReportRepository(databaseProvider.database()),
                new PipelineRunRepository(databaseProvider.database()),
                new VersionSelectionRepository(databaseProvider.database()),
                new TemporaryRepositoryRepository(databaseProvider.database()),
                new AgentLogRepository(databaseProvider.database()),
                Clock.systemUTC());
        registerService();
        addBehaviour(new SynthesisBehaviour());
    }

    private LongitudinalReportGenerator reportGenerator(PersistedReportSynthesizer synthesizer) {
        String apiKey = System.getenv().getOrDefault("GEMINI_API_KEY", "");
        if (apiKey.isBlank()) {
            return new DeterministicLongitudinalReportGenerator(synthesizer);
        }
        return new GeminiLongitudinalReportGenerator(
                HttpClient.newHttpClient(),
                System.getenv().getOrDefault(
                        "GEMINI_BASE_URL",
                        "https://generativelanguage.googleapis.com/v1beta/models/"),
                System.getenv().getOrDefault("GEMINI_MODEL", "gemini-2.5-flash"),
                apiKey);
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
            throw new IllegalStateException("Could not register LLMAgent", exception);
        }
    }

    private void respond(LlmExecutionResult execution, String runId) {
        ACLMessage response = new ACLMessage(ACLMessage.INFORM);
        response.addReceiver(new AID(COORDINATOR_AGENT, AID.ISLOCALNAME));
        response.setOntology(execution.ok()
                ? MessageOntology.LLM_REPORT_DONE.name()
                : MessageOntology.LLM_REPORT_FAILED.name());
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

    private final class SynthesisBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage message = receive();
            if (message == null) {
                block();
                return;
            }
            if (!MessageOntology.START_LLM_SYNTHESIS.name().equals(message.getOntology())) {
                return;
            }
            LlmSynthesisRequest request =
                    gson.fromJson(message.getContent(), LlmSynthesisRequest.class);
            respond(useCase.execute(request), request.runId());
        }
    }
}
