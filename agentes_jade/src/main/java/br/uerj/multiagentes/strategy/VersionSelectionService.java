package br.uerj.multiagentes.strategy;

import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class VersionSelectionService {
    public List<SemanticVersion> select(
            List<String> tags,
            VersioningStrategy strategy,
            int versionCount) {
        if (versionCount <= 0) {
            throw new IllegalArgumentException("version_count must be greater than zero");
        }
        List<SemanticVersion> versions = tags.stream()
                .map(SemanticVersion::parse)
                .flatMap(java.util.Optional::stream)
                .sorted(Comparator.reverseOrder())
                .toList();

        Map<String, SemanticVersion> selectedLines = new LinkedHashMap<>();
        for (SemanticVersion version : versions) {
            String line = strategy == VersioningStrategy.MAJOR
                    ? Integer.toString(version.major())
                    : version.minorLine();
            selectedLines.putIfAbsent(line, version);
            if (selectedLines.size() == versionCount) {
                break;
            }
        }
        List<SemanticVersion> selected = new ArrayList<>(selectedLines.values());
        selected.sort(Comparator.naturalOrder());
        return selected;
    }
}
