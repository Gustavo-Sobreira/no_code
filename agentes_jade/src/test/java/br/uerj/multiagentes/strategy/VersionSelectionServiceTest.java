package br.uerj.multiagentes.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import java.util.List;
import org.junit.jupiter.api.Test;

class VersionSelectionServiceTest {
    private final VersionSelectionService service = new VersionSelectionService();

    @Test
    void selectsLatestVersionFromEachMajorLine() {
        List<SemanticVersion> selected = service.select(
                List.of("v1.0.0", "v1.9.0", "v2.0.0", "v2.4.1", "v3.0.0", "invalid", "v4.0.0-rc1"),
                VersioningStrategy.MAJOR,
                3);

        assertEquals(
                List.of("v1.9.0", "v2.4.1", "v3.0.0"),
                selected.stream().map(SemanticVersion::tag).toList());
    }

    @Test
    void selectsLatestVersionFromEachMinorLine() {
        List<SemanticVersion> selected = service.select(
                List.of("v3.1.0", "v3.1.8", "v3.2.0", "v3.2.4", "v3.3.1"),
                VersioningStrategy.MINOR,
                3);

        assertEquals(
                List.of("v3.1.8", "v3.2.4", "v3.3.1"),
                selected.stream().map(SemanticVersion::tag).toList());
    }
}
