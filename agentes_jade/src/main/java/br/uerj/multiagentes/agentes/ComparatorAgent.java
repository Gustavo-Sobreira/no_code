package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.comparison.ComparisonExecutionResult;
import br.uerj.multiagentes.comparison.ComparisonUseCase;
import br.uerj.multiagentes.comparison.ProgressiveComparisonService;
import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.contracts.message.ComparisonRequest;
import br.uerj.multiagentes.persistence.MongoDatabaseProvider;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import br.uerj.multiagentes.persistence.repository.ComparisonResultRepository;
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
import org.bson.Document;

public final class ComparatorAgent extends Agent {
    private static final String SERVICE_NAME = "comparator_agent";
    private static final String COORDINATOR_AGENT = "coordinator_agent";

    private final Gson gson = new Gson();
    private MongoDatabaseProvider databaseProvider;
    private ComparisonUseCase useCase;

    @Override
    protected void setup() {
        databaseProvider = new MongoDatabaseProvider();
        useCase = new ComparisonUseCase(
                new ProgressiveComparisonService(),
                new CodeAnalysisResultRepository(databaseProvider.database()),
                new ComparisonResultRepository(databaseProvider.database()),
                new TemporaryRepositoryRepository(databaseProvider.database()),
                new AgentLogRepository(databaseProvider.database()),
                Clock.systemUTC());
        registerService();
        addBehaviour(new ComparisonBehaviour());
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
            throw new IllegalStateException("Could not register ComparatorAgent", exception);
        }
    }

    private void respond(ComparisonExecutionResult execution, String runId) {
        ACLMessage response = new ACLMessage(ACLMessage.INFORM);
        response.addReceiver(new AID(COORDINATOR_AGENT, AID.ISLOCALNAME));
        response.setOntology(execution.ok()
                ? MessageOntology.COMPARISON_DONE.name()
                : MessageOntology.COMPARISON_FAILED.name());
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

    private final class ComparisonBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage message = receive();
            if (message == null) {
                block();
                return;
            }
            if (!MessageOntology.START_COMPARISON.name().equals(message.getOntology())) {
                return;
            }
            ComparisonRequest request = gson.fromJson(message.getContent(), ComparisonRequest.class);
            respond(useCase.execute(request), request.runId());
        }
    }
}
