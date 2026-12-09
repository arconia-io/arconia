package io.arconia.dev.ui.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * An item of a card that shows a few mappings, such as the ports of a container and the ports
 * of the local machine they are published to. Each mapping is shown on its own line: the
 * source, which is the value the developer knows, and, highlighted next to it, the target,
 * which is the value the developer needs. A mapping to the same value is shown once. When
 * there are more mappings than the item shows at first, the rest are shown when the developer
 * asks for them.
 */
@Incubating
public final class MappingItem implements CardItem {

    private final String label;

    private final List<Mapping> mappings;

    @Nullable
    private final String icon;

    @Nullable
    private final String description;

    @Nullable
    private final Integer collapseAfter;

    private MappingItem(Builder builder) {
        Assert.hasText(builder.label, "label cannot be null or empty");
        Assert.notEmpty(builder.mappings, () -> "mappings of the item '%s' cannot be empty".formatted(builder.label));
        this.label = builder.label;
        this.mappings = List.copyOf(builder.mappings);
        this.icon = Names.validateOptional(builder.icon, "icon");
        this.description = Texts.orNull(builder.description);
        Assert.isTrue(builder.collapseAfter == null || builder.collapseAfter > 0,
                () -> "collapseAfter of the item '%s' must be greater than 0".formatted(builder.label));
        this.collapseAfter = builder.collapseAfter;
    }

    /**
     * The label of the item (e.g. {@code Ports}).
     */
    @Override
    public String getLabel() {
        return label;
    }

    /**
     * The mappings, in the order they are shown.
     */
    public List<Mapping> getMappings() {
        return mappings;
    }

    /**
     * The name of the icon shown before the label, if any.
     */
    @Nullable
    public String getIcon() {
        return icon;
    }

    /**
     * A one-sentence description of the mappings, shown when the developer points at the label,
     * if any.
     */
    @Nullable
    public String getDescription() {
        return description;
    }

    /**
     * How many mappings are shown at first, if not all of them. The others are shown when the
     * developer asks for them.
     */
    @Nullable
    public Integer getCollapseAfter() {
        return collapseAfter;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MappingItem item && this.label.equals(item.label) && this.mappings.equals(item.mappings)
                && Objects.equals(this.icon, item.icon) && Objects.equals(this.description, item.description)
                && Objects.equals(this.collapseAfter, item.collapseAfter);
    }

    @Override
    public int hashCode() {
        return Objects.hash(label, mappings, icon, description, collapseAfter);
    }

    @Override
    public String toString() {
        return "MappingItem[label=%s, mappings=%s, icon=%s, description=%s, collapseAfter=%s]".formatted(label, mappings, icon,
                description, collapseAfter);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * A mapping from one value to another.
     *
     * @param from the source, which is the value the developer knows (e.g. the port {@code
     *             5432} of a container)
     * @param to the target, which is the value the developer needs (e.g. the port {@code 54321}
     *           of the local machine)
     */
    public record Mapping(String from, String to) {

        public Mapping {
            Assert.hasText(from, "from cannot be null or empty");
            Assert.hasText(to, "to cannot be null or empty");
        }

    }

    /**
     * Builder for {@link MappingItem}.
     */
    public static final class Builder {

        @Nullable
        private String label;
        private final List<Mapping> mappings = new ArrayList<>();
        @Nullable
        private String icon;
        @Nullable
        private String description;
        @Nullable
        private Integer collapseAfter;

        private Builder() {}

        /**
         * The label of the item (e.g. {@code Ports}).
         */
        public Builder label(String label) {
            this.label = label;
            return this;
        }

        /**
         * Adds a mapping, shown after those added before it.
         *
         * @param from the source, which is the value the developer knows
         * @param to the target, which is the value the developer needs
         */
        public Builder mapping(String from, String to) {
            this.mappings.add(new Mapping(from, to));
            return this;
        }

        /**
         * The name of the icon shown before the label, from the
         * <a href="https://lucide.dev/icons">Lucide</a> icon set, if any.
         */
        public Builder icon(@Nullable String icon) {
            this.icon = icon;
            return this;
        }

        /**
         * A one-sentence description of the mappings (e.g. {@code The ports of the container,
         * each with the port of this machine it is published to}), if any. It is shown when the
         * developer points at the label.
         */
        public Builder description(@Nullable String description) {
            this.description = description;
            return this;
        }

        /**
         * How many mappings to show at first (e.g. {@code 6}), when the item can have many, such
         * as the ports of a container. When there are more, the others are shown when the
         * developer asks for them. By default, all the mappings are shown.
         */
        public Builder collapseAfter(int collapseAfter) {
            this.collapseAfter = collapseAfter;
            return this;
        }

        public MappingItem build() {
            return new MappingItem(this);
        }

    }

}
