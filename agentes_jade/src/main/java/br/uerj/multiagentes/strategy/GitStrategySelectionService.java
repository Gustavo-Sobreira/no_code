package br.uerj.multiagentes.strategy;

import br.uerj.multiagentes.contracts.enums.AnalysisGranularity;
import br.uerj.multiagentes.contracts.message.StartGitStrategyCommand;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class GitStrategySelectionService {
    private final GitHistoryReader historyReader;
    private final VersionSelectionService versionSelectionService;

    public GitStrategySelectionService(
            GitHistoryReader historyReader,
            VersionSelectionService versionSelectionService) {
        this.historyReader = historyReader;
        this.versionSelectionService = versionSelectionService;
    }

    public StrategySelection select(StartGitStrategyCommand command)
            throws IOException, InterruptedException {
        Path repositoryPath = Path.of(command.repositoryPath());
        List<String> tags = historyReader.tags(repositoryPath);
        List<SemanticVersion> selectedVersions = versionSelectionService.select(
                tags,
                command.versioningStrategy(),
                command.versionCount());
        if (selectedVersions.isEmpty()) {
            throw new IllegalArgumentException("No valid stable SemVer tags were found");
        }
        return command.granularity() == AnalysisGranularity.COMMIT
                ? selectCommits(repositoryPath, tags, selectedVersions, command.maxCommitsPerMinor())
                : selectVersions(repositoryPath, selectedVersions);
    }

    private StrategySelection selectVersions(
            Path repositoryPath,
            List<SemanticVersion> versions) throws IOException, InterruptedException {
        List<SelectedRevision> revisions = new ArrayList<>();
        String previousTag = "";
        for (SemanticVersion version : versions) {
            RevisionMetadata metadata = historyReader.metadata(
                    repositoryPath,
                    version.tag(),
                    version.tag(),
                    version.normalized());
            revisions.add(new SelectedRevision(
                    metadata,
                    historyReader.changedFiles(repositoryPath, previousTag, version.tag())));
            previousTag = version.tag();
        }
        return new StrategySelection(List.copyOf(revisions), false);
    }

    private StrategySelection selectCommits(
            Path repositoryPath,
            List<String> tags,
            List<SemanticVersion> selectedVersions,
            int requestedLimit) throws IOException, InterruptedException {
        int limit = Math.min(requestedLimit > 0 ? requestedLimit : 30, 30);
        SemanticVersion target = selectedVersions.get(selectedVersions.size() - 1);
        SemanticVersion boundary = tags.stream()
                .map(SemanticVersion::parse)
                .flatMap(java.util.Optional::stream)
                .filter(version -> version.compareTo(target) < 0)
                .filter(version -> !version.minorLine().equals(target.minorLine()))
                .max(Comparator.naturalOrder())
                .orElse(null);
        String range = boundary == null
                ? target.tag()
                : boundary.tag() + ".." + target.tag();

        List<RevisionMetadata> commitMetadata = new ArrayList<>();
        for (String commit : historyReader.commits(repositoryPath, range)) {
            commitMetadata.add(historyReader.metadata(
                    repositoryPath,
                    commit,
                    target.tag(),
                    target.normalized()));
        }
        commitMetadata.sort(Comparator
                .comparing(RevisionMetadata::committerDate)
                .thenComparing(RevisionMetadata::commitSha));

        boolean truncated = commitMetadata.size() > limit;
        List<RevisionMetadata> limited = truncated
                ? commitMetadata.subList(commitMetadata.size() - limit, commitMetadata.size())
                : commitMetadata;
        List<SelectedRevision> revisions = new ArrayList<>();
        for (RevisionMetadata metadata : limited) {
            revisions.add(new SelectedRevision(
                    metadata,
                    historyReader.commitChangedFiles(repositoryPath, metadata.commitSha())));
        }
        return new StrategySelection(List.copyOf(revisions), truncated);
    }
}
