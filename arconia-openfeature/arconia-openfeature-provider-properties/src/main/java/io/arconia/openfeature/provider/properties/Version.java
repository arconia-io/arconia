package io.arconia.openfeature.provider.properties;

import java.util.ArrayList;
import java.util.List;

import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;

/**
 * A version made of numbers separated by dots, such as {@code 2.4.0}.
 * <p>
 * Versions are compared number by number, and missing numbers count as zero, so
 * {@code 2.4} and {@code 2.4.0} are equal. A qualifier or build metadata, as in
 * {@code 2.4.0-SNAPSHOT}, {@code 2.4.0+build.5}, or {@code 2.4.0.RELEASE}, is ignored: a
 * snapshot of a version is treated as that version. A qualifier after a dot needs at least
 * two numbers before it, so that {@code 2.x} is not taken for version 2.
 */
@Internal
public record Version(List<Integer> numbers) implements Comparable<Version> {

    public Version {
        Assert.notEmpty(numbers, "numbers cannot be null or empty");
        numbers = List.copyOf(numbers);
    }

    /**
     * Parses a version.
     * @throws IllegalArgumentException if the text is not a version
     */
    public static Version parse(String text) {
        Assert.hasText(text, "text cannot be null or empty");
        String withoutQualifier = text.strip().split("[-+]", 2)[0];
        List<Integer> numbers = new ArrayList<>();
        for (String part : withoutQualifier.split("\\.", -1)) {
            if (numbers.size() >= 2 && !part.isEmpty() && Character.isLetter(part.charAt(0))) {
                // A qualifier after a dot, as in 2.4.0.RELEASE.
                break;
            }
            if (part.isEmpty() || !part.chars().allMatch(c -> c >= '0' && c <= '9')) {
                throw new IllegalArgumentException("'%s' is not a valid version".formatted(text));
            }
            try {
                numbers.add(Integer.parseInt(part));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("'%s' is not a valid version".formatted(text), ex);
            }
        }
        return new Version(numbers);
    }

    @Override
    public int compareTo(Version other) {
        int length = Math.max(numbers.size(), other.numbers.size());
        for (int i = 0; i < length; i++) {
            int result = Integer.compare(number(i), other.number(i));
            if (result != 0) {
                return result;
            }
        }
        return 0;
    }

    private int number(int index) {
        return index < numbers.size() ? numbers.get(index) : 0;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Version version && compareTo(version) == 0;
    }

    @Override
    public int hashCode() {
        // Trailing zeros are left out, so that equal versions have the same hash code.
        int significant = numbers.size();
        while (significant > 1 && numbers.get(significant - 1) == 0) {
            significant--;
        }
        return numbers.subList(0, significant).hashCode();
    }

    @Override
    public String toString() {
        return String.join(".", numbers.stream().map(String::valueOf).toList());
    }

}
