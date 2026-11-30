package io.arconia.dev.ui.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * A piece of information with a label and one or more values.
 * <p>
 * Create an item with {@link #of(String, String)}, or with {@link #code(String, String)} when
 * its values are code. Use the {@link #builder() builder} to also give it an icon.
 * <p>
 * A {@code null} value is left out, so that an item built from the state of the application
 * doesn't have to check for it. An item without any value is shown with a dash.
 */
@Incubating
public final class InfoItem implements CardItem {

    private final String label;

    private final List<String> values;

    @Nullable
    private final String icon;

    private final boolean code;

    private InfoItem(Builder builder) {
        Assert.hasText(builder.label, "label cannot be null or empty");
        this.label = builder.label;
        this.values = valuesOf(builder.values);
        this.icon = Names.validateOptional(builder.icon, "icon");
        this.code = builder.code;
    }

    private static List<String> valuesOf(@Nullable List<? extends @Nullable String> values) {
        List<String> known = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value != null) {
                    known.add(value);
                }
            }
        }
        return List.copyOf(known);
    }

    /**
     * Creates an item with a single value.
     *
     * @param label the label of the item (e.g. {@code Image})
     * @param value the value, or {@code null} when it is unknown
     */
    public static InfoItem of(String label, @Nullable String value) {
        return builder().label(label).value(value).build();
    }

    /**
     * Creates an item with several values.
     *
     * @param label the label of the item (e.g. {@code Ports})
     * @param values the values, which can be empty
     */
    public static InfoItem of(String label, List<? extends @Nullable String> values) {
        return builder().label(label).values(values).build();
    }

    /**
     * Creates an item with a single value that is code, such as the name of a class.
     *
     * @param label the label of the item (e.g. {@code Class})
     * @param value the value, or {@code null} when it is unknown
     */
    public static InfoItem code(String label, @Nullable String value) {
        return builder().label(label).value(value).code(true).build();
    }

    /**
     * Creates an item with several values that are code, such as the names of beans.
     *
     * @param label the label of the item (e.g. {@code Depends on})
     * @param values the values, which can be empty
     */
    public static InfoItem code(String label, List<? extends @Nullable String> values) {
        return builder().label(label).values(values).code(true).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * The label of the item (e.g. {@code Ports}).
     */
    @Override
    public String getLabel() {
        return label;
    }

    /**
     * The values of the item, none of which is {@code null}. The list is empty when the
     * information is unknown.
     */
    public List<String> getValues() {
        return values;
    }

    /**
     * The name of the icon shown next to the label, from the
     * <a href="https://lucide.dev/icons">Lucide</a> icon set, if any.
     */
    @Nullable
    public String getIcon() {
        return icon;
    }

    /**
     * Whether the values are code, such as the name of a class or of a container image. Code is
     * shown in a fixed-width font.
     */
    public boolean isCode() {
        return code;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof InfoItem item && this.label.equals(item.label) && this.values.equals(item.values)
                && Objects.equals(this.icon, item.icon) && this.code == item.code;
    }

    @Override
    public int hashCode() {
        return Objects.hash(label, values, icon, code);
    }

    @Override
    public String toString() {
        return "InfoItem[label=%s, values=%s, icon=%s, code=%s]".formatted(label, values, icon, code);
    }

    /**
     * Builder for {@link InfoItem}.
     */
    public static final class Builder {

        @Nullable
        private String label;
        @Nullable
        private List<? extends @Nullable String> values;
        @Nullable
        private String icon;
        private boolean code;

        private Builder() {}

        /**
         * The label of the item (e.g. {@code Ports}).
         */
        public Builder label(String label) {
            this.label = label;
            return this;
        }

        /**
         * The single value of the item, or {@code null} when it is unknown.
         */
        public Builder value(@Nullable String value) {
            this.values = Stream.ofNullable(value).toList();
            return this;
        }

        /**
         * The values of the item, which can be empty.
         */
        public Builder values(@Nullable List<? extends @Nullable String> values) {
            this.values = values;
            return this;
        }

        /**
         * The name of the icon shown next to the label, from the <a
         * href="https://lucide.dev/icons">Lucide</a> icon set, if any. It can only contain
         * lowercase letters, digits, and single hyphens between them. If the icon doesn't
         * exist, the item is shown without one.
         */
        public Builder icon(@Nullable String icon) {
            this.icon = icon;
            return this;
        }

        /**
         * Whether the values are code, such as the name of a class or
         * of a container image. Code is shown in a fixed-width font.
         */
        public Builder code(boolean code) {
            this.code = code;
            return this;
        }

        public InfoItem build() {
            return new InfoItem(this);
        }

    }

}
