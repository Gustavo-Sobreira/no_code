package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.contracts.message.StartGitStrategyCommand;
import br.uerj.multiagentes.git.ProcessCommandRunner;
import br.uerj.multiagentes.persistence.MongoDatabaseProvider;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.TemporaryRepositoryRepository;
import br.uerj.multiagentes.persistence.repository.VersionSelectionRepository;
import br.uerj.multiagentes.strategy.GitHistoryReader;
import br.uerj.multiagentes.strategy.GitStrategyExecutionResult;
import br.uerj.multiagentes.strategy.GitStrategySelectionService;
import br.uerj.multiagentes.strategy.GitStrategyUseCase;
import br.uerj.multiagentes.strategy.TemporaryRepositoryMaterializer;
import br.uerj.multiagentes.strategy.VersionSelectionService;
import com.google.gson.Gson;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.domain.DFService;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;
import jade.lang.acl.ACLMessage;
import java.nio.file.Path;
import java.time.Clock;
import org.bson.Document;

public final class GitStrategistAgent extends Agent {
    private static final String SERVICE_NAME = "git_strategist_agent";
    private static final String COORDINATOR_AGENT = "coordinator_agent";

    private final Gson gson = new Gson();
    private MongoDatabaseProvider databaseProvider;
    private GitStrategyUseCase useCase;

    @Override
    protected void setup() {
        databaseProvider = new MongoDatabaseProvider();
        GitHistoryReader historyReader = new GitHistoryReader(new ProcessCommandRunner());
        useCase = new GitStrategyUseCase(
                new GitStrategySelectionService(historyReader, new VersionSelectionService()),
                new TemporaryRepositoryMaterializer(
                        Path.of(System.getenv().getOrDefault("TEMP_REPOSITORIES_ROOT", "/data/repos_temp")),
                        historyReader),
                new VersionSelectionRepository(databaseProvider.database()),
                new TemporaryRepositoryRepository(databaseProvider.database()),
                new AgentLogRepository(databaseProvider.database()),
                Clock.systemUTC());
        registerService();
        addBehaviour(new StrategyBehaviour());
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
            throw new IllegalStateException("Could not register GitStrategistAgent", exception);
        }
    }

    private void respond(GitStrategyExecutionResult execution, StartGitStrategyCommand command) {
        ACLMessage response = new ACLMessage(ACLMessage.INFORM);
        response.addReceiver(new AID(COORDINATOR_AGENT, AID.ISLOCALNAME));
        response.setOntology(execution.ok()
                ? MessageOntology.REPOS_READY.name()
                : MessageOntology.REPOS_FAILED.name());
        Document payload = execution.ok()
                ? Document.parse(gson.toJson(execution.result()))
                : new Document("run_id", command.runId())
                        .append("repository_path", command.repositoryPath())
                        .append("reason", execution.reason());
        payload.append("source_agent", SERVICE_NAME);
        payload.append("target_agent", COORDINATOR_AGENT);
        response.setContent(payload.toJson());
        send(response);
    }

    private final class StrategyBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage message = receive();
            if (message == null) {
                block();
                return;
            }
            if (!MessageOntology.START_GIT_STRATEGY.name().equals(message.getOntology())) {
                return;
            }
            StartGitStrategyCommand command = gson.fromJson(
                    message.getContent(),
                    StartGitStrategyCommand.class);
            respond(useCase.execute(command), command);
        }
    }
}
