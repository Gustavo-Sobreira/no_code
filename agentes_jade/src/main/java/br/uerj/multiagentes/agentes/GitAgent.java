package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.contracts.message.GitRepositoryResult;
import br.uerj.multiagentes.contracts.message.StartPipelineCommand;
import br.uerj.multiagentes.git.GitRepositoryIntakeService;
import br.uerj.multiagentes.git.GitRepositoryPathResolver;
import br.uerj.multiagentes.git.GitRepositoryStorageService;
import br.uerj.multiagentes.git.ProcessCommandRunner;
import br.uerj.multiagentes.persistence.MongoDatabaseProvider;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.GitRepositoryRepository;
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

public final class GitAgent extends Agent {
    private static final String GIT_SERVICE = "git_agent";
    private static final String COORDINATOR_AGENT = "coordinator_agent";

    private final Gson gson = new Gson();

    private MongoDatabaseProvider databaseProvider;
    private GitRepositoryIntakeService intakeService;

    @Override
    protected void setup() {
        databaseProvider = new MongoDatabaseProvider();
        String storageRoot = System.getenv().getOrDefault(
                "GIT_REPOSITORIES_ROOT",
                "/data/git-repositories");
        intakeService = new GitRepositoryIntakeService(
                new GitRepositoryStorageService(
                        new GitRepositoryPathResolver(Path.of(storageRoot)),
                        new ProcessCommandRunner()),
                new GitRepositoryRepository(databaseProvider.database()),
                new AgentLogRepository(databaseProvider.database()),
                Clock.systemUTC());
        registerService();
        addBehaviour(new RepositoryStorageBehaviour());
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
        service.setType(GIT_SERVICE);
        service.setName(GIT_SERVICE);
        description.addServices(service);
        try {
            DFService.register(this, description);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not register GitAgent", exception);
        }
    }

    private void reply(GitRepositoryResult result) {
        MessageOntology ontology = result.ok()
                ? MessageOntology.GIT_REPOSITORY_READY
                : MessageOntology.GIT_REPOSITORY_FAILED;
        ACLMessage response = new ACLMessage(ACLMessage.INFORM);
        response.addReceiver(new AID(COORDINATOR_AGENT, AID.ISLOCALNAME));
        response.setOntology(ontology.name());
        Document payload = Document.parse(gson.toJson(result));
        payload.append("source_agent", GIT_SERVICE);
        payload.append("target_agent", COORDINATOR_AGENT);
        response.setContent(payload.toJson());
        send(response);
    }

    private final class RepositoryStorageBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage message = receive();
            if (message == null) {
                block();
                return;
            }
            if (!MessageOntology.START_PIPELINE.name().equals(message.getOntology())) {
                return;
            }

            try {
                StartPipelineCommand command = gson.fromJson(
                        message.getContent(),
                        StartPipelineCommand.class);
                reply(intakeService.execute(command));
            } catch (Exception exception) {
                String reason = exception.getMessage() == null
                        ? exception.getClass().getSimpleName()
                        : exception.getMessage();
                Document source = safePayload(message.getContent());
                GitRepositoryResult failed = new GitRepositoryResult(
                        source.getString("run_id"),
                        source.getString("repository_url"),
                        "",
                        null,
                        0,
                        null,
                        "",
                        false,
                        reason);
                reply(failed);
            }
        }

        private Document safePayload(String content) {
            try {
                return Document.parse(content);
            } catch (Exception ignored) {
                return new Document("run_id", "unknown")
                        .append("repository_url", "");
            }
        }
    }
}
