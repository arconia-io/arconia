package io.arconia.dev.ui.server.error;

import java.io.PrintWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.springframework.web.util.HtmlUtils;

/**
 * The stack trace of an exception as HTML, for the page of a failed request.
 * <p>
 * The exception that reaches the page is often a wrapper around the one that explains the
 * failure, which a regular stack trace shows last. The trace can also be written starting
 * from that root cause. In both orders, application frames and library frames are marked
 * differently, so that the developer's own code stands out.
 * <p>
 * Each order is cut short at {@link #MAX_LENGTH} characters. A real stack trace is far
 * shorter, even with several causes, but a long chain of causes or a very long message would
 * make a page too large to build and show.
 */
final class DevUiStackTrace {

    /**
     * The maximum length, in characters, of the stack trace shown in each order.
     */
    static final int MAX_LENGTH = 100_000;

    static final String CUT_SHORT = "... (the rest of the stack trace is too long to show)";

    private static final String FRAME_PREFIX = "at ";

    private final Throwable exception;

    private final List<String> applicationPackages;

    DevUiStackTrace(Throwable exception, List<String> applicationPackages) {
        this.exception = exception;
        this.applicationPackages = applicationPackages;
    }

    /**
     * The exception that started the failure: the last one in the chain of causes.
     */
    Throwable rootCause() {
        List<Throwable> chain = chain();
        return chain.getLast();
    }

    boolean hasCause() {
        return chain().size() > 1;
    }

    /**
     * The trace in the order Java prints it: the exception first, then each of its causes.
     */
    String original() {
        LimitedWriter trace = new LimitedWriter();
        this.exception.printStackTrace(new PrintWriter(trace));
        return html(trace);
    }

    /**
     * The trace starting from the root cause, followed by each exception that wraps it.
     * Frames that an exception shares with the one it wraps are shown once, under the wrapped
     * exception.
     */
    String rootCauseFirst() {
        List<Throwable> chain = chain().reversed();
        LimitedWriter trace = new LimitedWriter();
        StackTraceElement[] causeFrames = new StackTraceElement[0];
        for (Throwable throwable : chain) {
            if (trace.isFull()) {
                break;
            }
            trace.write(((throwable == chain.getFirst()) ? "" : "Wrapped by: ") + throwable + "\n");
            StackTraceElement[] frames = throwable.getStackTrace();
            int common = commonFrames(frames, causeFrames);
            for (int i = 0; i < frames.length - common && !trace.isFull(); i++) {
                trace.write("\t" + FRAME_PREFIX + frames[i] + "\n");
            }
            if (common > 0) {
                trace.write("\t... " + common + " common frames omitted\n");
            }
            causeFrames = frames;
        }
        return html(trace);
    }

    /**
     * The trace as HTML, with the frames of the application marked, and a note at the end when
     * it was cut short.
     */
    private String html(LimitedWriter trace) {
        StringBuilder html = new StringBuilder();
        for (String line : trace.toString().strip().split("\\R")) {
            String text = line.strip();
            if (text.startsWith(FRAME_PREFIX)) {
                appendFrame(html, line, className(text.substring(FRAME_PREFIX.length())));
            } else {
                html.append(escape(line)).append('\n');
            }
        }
        if (trace.isFull()) {
            html.append(CUT_SHORT);
        }
        return html.toString().stripTrailing();
    }

    /**
     * The exception and its causes, in that order. If the chain loops back on itself, it
     * stops before repeating.
     */
    private List<Throwable> chain() {
        List<Throwable> chain = new ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable throwable = this.exception; throwable != null && seen.add(throwable); throwable = throwable.getCause()) {
            chain.add(throwable);
        }
        return chain;
    }

    /**
     * How many frames two traces share, counting from the frame where the thread started.
     */
    private static int commonFrames(StackTraceElement[] frames, StackTraceElement[] otherFrames) {
        int common = 0;
        while (common < frames.length && common < otherFrames.length
                && frames[frames.length - 1 - common].equals(otherFrames[otherFrames.length - 1 - common])) {
            common++;
        }
        return common;
    }

    private void appendFrame(StringBuilder html, String line, String className) {
        if (this.applicationPackages.isEmpty()) {
            html.append(escape(line)).append('\n');
            return;
        }
        html.append("<span class=\"").append(belongsToTheApplication(className) ? "application" : "library").append("\">")
                .append(escape(line)).append("</span>\n");
    }

    private boolean belongsToTheApplication(String className) {
        return this.applicationPackages.stream().anyMatch(packageName -> className.startsWith(packageName + "."));
    }

    /**
     * Extracts the class name from a frame as Java prints it: an optional class loader and
     * module name, then the class and method name, then the source location.
     */
    private static String className(String frame) {
        int location = frame.indexOf('(');
        String method = (location >= 0) ? frame.substring(0, location) : frame;
        method = method.substring(method.lastIndexOf('/') + 1);
        int methodName = method.lastIndexOf('.');
        return (methodName >= 0) ? method.substring(0, methodName) : method;
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text);
    }

    /**
     * A writer that keeps the first {@link #MAX_LENGTH} characters written to it and ignores
     * the rest, so that a huge trace is never held in memory in full.
     */
    private static final class LimitedWriter extends Writer {

        private final StringBuilder text = new StringBuilder();

        private boolean full;

        @Override
        public void write(char[] chars, int offset, int length) {
            this.text.append(chars, offset, keep(length));
        }

        @Override
        public void write(String string) {
            write(string, 0, string.length());
        }

        @Override
        public void write(String string, int offset, int length) {
            this.text.append(string, offset, offset + keep(length));
        }

        /**
         * How many of the characters to write fit, noting when some don't.
         */
        private int keep(int length) {
            int room = MAX_LENGTH - this.text.length();
            if (length > room) {
                this.full = true;
                return Math.max(room, 0);
            }
            return length;
        }

        boolean isFull() {
            return this.full;
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}

        @Override
        public String toString() {
            return this.text.toString();
        }

    }

}
