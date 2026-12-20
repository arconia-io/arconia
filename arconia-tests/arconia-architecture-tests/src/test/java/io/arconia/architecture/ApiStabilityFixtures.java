package io.arconia.architecture;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.annotations.Internal;

/**
 * Types exposing an internal type, where only the ones that are part of the API break the rules, and
 * incubating types and methods outside of the stable modules.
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

    @Incubating
    static class IncubatingType {}

    static class IncubatingMethod {

        @Incubating
        void incubating() {}

    }

}
