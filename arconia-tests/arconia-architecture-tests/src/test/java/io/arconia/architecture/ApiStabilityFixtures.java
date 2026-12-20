package io.arconia.architecture;

import io.arconia.core.annotations.Internal;

/**
 * Types exposing an internal type, where only the ones that are part of the API break the rules.
 */
public final class ApiStabilityFixtures {

    private ApiStabilityFixtures() {}

    @Internal
    public static class InternalType {

        public static class NestedType {}

    }

    public static class ExposedReturnType {

        public InternalType expose() {
            return new InternalType();
        }

    }

    public static class ExposedNestedType {

        public void expose(InternalType.NestedType type) {}

    }

    public static class InternalParent extends InternalType {}

    public static class InternalMethod {

        @Internal
        public InternalType expose() {
            return new InternalType();
        }

    }

    static class NonPublicType {

        public InternalType expose() {
            return new InternalType();
        }

    }

}
