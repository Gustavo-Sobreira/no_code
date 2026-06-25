package br.uerj.multiagentes.strategy;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record SemanticVersion(String tag, int major, int minor, int patch)
        implements Comparable<SemanticVersion> {
    private static final Pattern PATTERN =
            Pattern.compile("^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)$");

    public static Optional<SemanticVersion> parse(String tag) {
        if (tag == null) {
            return Optional.empty();
        }
        Matcher matcher = PATTERN.matcher(tag.trim());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(new SemanticVersion(
                tag.trim(),
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3))));
    }

    public String normalized() {
        return major + "." + minor + "." + patch;
    }

    public String minorLine() {
        return major + "." + minor;
    }

    @Override
    public int compareTo(SemanticVersion other) {
        int majorComparison = Integer.compare(major, other.major);
        if (majorComparison != 0) {
            return majorComparison;
        }
        int minorComparison = Integer.compare(minor, other.minor);
        return minorComparison != 0 ? minorComparison : Integer.compare(patch, other.patch);
    }
}
