package io.arconia.dev.ui.api;

import java.util.HashSet;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * A cell of a {@link TableRow}. There are a few kinds of cells, each with what the table needs
 * to show it, and every kind has a text.
 * <p>
 * Create a cell with one of the methods of this interface, such as {@link #text(String)} or
 * {@link #status(Status)}.
 */
@Incubating
public sealed interface TableCell {

    /**
     * The text the cell shows. For a choice, it is the selected option. For a button, a status,
     * or a badge, it is the label. For a link, it is the text of the link.
     */
    String text();

    /**
     * Creates a cell that shows a text, which can be empty. A {@code null} text, which is
     * common for values read from the application, gives an empty cell.
     */
    static TableCell text(@Nullable String text) {
        return new Text((text != null) ? text : "");
    }

    /**
     * Creates a cell for a text that should not be visible to everyone looking at the screen,
     * such as a password. The text is hidden until the developer reveals it, and it is ignored
     * when the table is filtered or sorted. A {@code null} text gives an empty cell, with
     * nothing to reveal.
     */
    static TableCell secret(@Nullable String text) {
        return (text != null) ? new Secret(text) : new Text("");
    }

    /**
     * Creates a cell that shows a text as code, such as a statement or a command, in a
     * fixed-width font. A {@code null} text gives an empty cell.
     */
    static TableCell code(@Nullable String text) {
        return new Code((text != null) ? text : "");
    }

    /**
     * Creates a cell that shows one of several options and lets the developer choose another.
     * The chosen option is passed to the page action with the given name, together with the
     * identifier of the row.
     *
     * @param action the name of an action declared by the page
     * @param selected the option the cell shows, which must be one of the options
     * @param options the options the developer can choose from
     */
    static TableCell choice(String action, String selected, List<String> options) {
        return new Choice(action, selected, options);
    }

    /**
     * Creates a cell with a button that runs an action on the row, such as clearing a cache.
     * The click is passed to the page action with the given name, together with the identifier
     * of the row and an empty value.
     *
     * @param action the name of an action declared by the page
     * @param label the label of the button (e.g. {@code Clear})
     */
    static TableCell button(String action, String label) {
        return new Button(action, label);
    }

    /**
     * Creates a cell that shows the status of the subject of the row, as a word or two in the
     * color of its level, such as "Up" for a part of the application that works. Rows can be
     * searched and sorted by the text of the status.
     */
    static TableCell status(Status status) {
        return new StatusBadge(status);
    }

    /**
     * Creates a cell that shows a short text as a plain badge, to set it apart from the
     * surrounding text, such as the kind of the subject of the row.
     */
    static TableCell badge(String text) {
        return new Badge(text, BadgeEmphasis.NONE);
    }

    /**
     * Creates a cell that shows a short text as a badge with the given emphasis, which helps to
     * tell the badges of a column apart at a glance, such as the HTTP method of a mapping. A
     * badge doesn't indicate whether something is wrong. Use {@link #status(Status)} for that.
     */
    static TableCell badge(String text, BadgeEmphasis emphasis) {
        return new Badge(text, emphasis);
    }

    /**
     * Creates a cell that shows a text as a link to a page outside the Dev UI, which opens in a
     * new tab, such as a path of the application that a browser can open.
     *
     * @param text the text of the link
     * @param url the target of the link: an HTTP or HTTPS URL, or a path of the application
     *            itself that starts with a slash, which is relative to its context path
     */
    static TableCell link(String text, String url) {
        return new Link(text, url);
    }

    /**
     * A cell that shows a text, which can be empty.
     */
    record Text(String text) implements TableCell {

        public Text {
            Assert.notNull(text, "text cannot be null");
        }

    }

    /**
     * A cell whose text is hidden until the developer reveals it.
     */
    record Secret(String text) implements TableCell {

        public Secret {
            Assert.notNull(text, "text cannot be null");
        }

        /**
         * Leaves the text out, so that it doesn't end up in a log.
         */
        @Override
        public String toString() {
            return "Secret[text=****]";
        }

    }

    /**
     * A cell whose text is shown as code.
     */
    record Code(String text) implements TableCell {

        public Code {
            Assert.notNull(text, "text cannot be null");
        }

    }

    /**
     * A cell that shows one of several options and lets the developer choose another, which is
     * passed to the page action with the given name.
     */
    record Choice(String action, String selected, List<String> options) implements TableCell {

        public Choice {
            Names.validate(action, "action");
            Assert.notEmpty(options, "options cannot be null or empty");
            options.forEach(option -> Assert.hasText(option, "options cannot contain null or empty elements"));
            Assert.isTrue(new HashSet<>(options).size() == options.size(), "options cannot contain the same text twice");
            // A list that rejects null elements throws when asked whether it contains null.
            Assert.isTrue(selected != null && options.contains(selected), () -> "selected '%s' is not one of the options".formatted(selected));
            options = List.copyOf(options);
        }

        @Override
        public String text() {
            return this.selected;
        }

    }

    /**
     * A cell with a button. A click is passed to the page action with the given name.
     */
    record Button(String action, String label) implements TableCell {

        public Button {
            Names.validate(action, "action");
            Assert.hasText(label, "label cannot be null or empty");
        }

        @Override
        public String text() {
            return this.label;
        }

    }

    /**
     * A cell that shows a status, in the color of its level.
     */
    record StatusBadge(Status status) implements TableCell {

        public StatusBadge {
            Assert.notNull(status, "status cannot be null");
        }

        @Override
        public String text() {
            return this.status.text();
        }

    }

    /**
     * A cell that shows a short text as a badge with the given emphasis.
     */
    record Badge(String text, BadgeEmphasis emphasis) implements TableCell {

        public Badge {
            Assert.hasText(text, "text cannot be null or empty");
            Assert.notNull(emphasis, "emphasis cannot be null");
        }

    }

    /**
     * A cell that shows a text as a link: to an HTTP or HTTPS URL,
     * or to a path of the application itself that starts with a slash.
     */
    record Link(String text, String url) implements TableCell {

        public Link {
            Assert.hasText(text, "text cannot be null or empty");
            Urls.validateLink(url, text);
        }

    }

}
