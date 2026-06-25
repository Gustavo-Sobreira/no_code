package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.contracts.message.SeniorAnalysisRequest;
import br.uerj.multiagentes.persistence.MongoDatabaseProvider;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import br.uerj.multiagentes.persistence.repository.ComparisonResultRepository;
import br.uerj.multiagentes.persistence.repository.SeniorAssessmentRepository;
import br.uerj.multiagentes.persistence.repository.TemporaryRepositoryRepository;
import br.uerj.multiagentes.senior.SeniorAssessmentEngine;
import br.uerj.multiagentes.senior.SeniorAssessmentExecutionResult;
import br.uerj.multiagentes.senior.SeniorAssessmentUseCase;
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

abstract class AbstractSeniorAgent extends Agent {
    private static final String COORDINATOR_AGENT = "coordinator_agent";

    private final Gson gson = new Gson();
    private MongoDatabaseProvider databaseProvider;
    private SeniorAssessmentUseCase useCase;

    protected abstract String serviceName();

    protected abstract String assessmentType();

    protected abstract String startOntology();

    protected abstract String doneOntology();

    protected abstract String failedOntology();

    protected abstract SeniorAssessmentEngine assessmentEngine();

    @Override
    protected final void setup() {
        databaseProvider = new MongoDatabaseProvider();
        useCase = new SeniorAssessmentUseCase(
                assessmentType(),
                serviceName(),
                assessmentEngine(),
                new CodeAnalysisResultRepository(databaseProvider.database()),
                new ComparisonResultRepository(databaseProvider.database()),
                new TemporaryRepositoryRepository(databaseProvider.database()),
                new SeniorAssessmentRepository(databaseProvider.database()),
                new AgentLogRepository(databaseProvider.database()),
                Clock.systemUTC());
        registerService();
        addBehaviour(new SeniorAssessmentBehaviour());
    }

    @Override
    protected final void takeDown() {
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
        service.setType(serviceName());
        service.setName(serviceName());
        description.addServices(service);
        try {
            DFService.register(this, description);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not register " + serviceName(), exception);
        }
    }

    private void respond(SeniorAssessmentExecutionResult execution, String runId) {
        ACLMessage response = new ACLMessage(ACLMessage.INFORM);
        response.addReceiver(new AID(COORDINATOR_AGENT, AID.ISLOCALNAME));
        response.setOntology(execution.ok() ? doneOntology() : failedOntology());
        Document payload = execution.result() == null
                ? new Document("run_id", runId)
                : Document.parse(gson.toJson(execution.result()));
        if (!execution.ok()) {
            payload.append("reason", execution.reason());
        }
        payload.append("source_agent", serviceName());
        payload.append("target_agent", COORDINATOR_AGENT);
        response.setContent(payload.toJson());
        send(response);
    }

    private final class SeniorAssessmentBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage message = receive();
            if (message == null) {
                block();
                return;
            }
            if (!startOntology().equals(message.getOntology())) {
                return;
            }
            SeniorAnalysisRequest request =
                    gson.fromJson(message.getContent(), SeniorAnalysisRequest.class);
            respond(useCase.execute(request), request.runId());
        }
    }
}
