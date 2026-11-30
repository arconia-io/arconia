package io.arconia.dev.ui.server.logging;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.function.Consumer;

import io.arconia.core.annotations.Internal;

/**
 * The most recent log lines of the application, kept for the Dev UI console.
 * <p>
 * There is one instance per JVM. Spring Boot DevTools restarts the application by reloading
 * its classes, but not the classes of its libraries. So the lines survive a restart, and the
 * console shows the run that ended followed by the new one.
 * <p>
 * Adding a line never blocks. Logging must not slow down because someone is looking at the
 * console, or has stopped reading it.
 */
@Internal
public final class ApplicationLogs {

    static final int CAPACITY = 2000;

    /**
     * The maximum number of lines queued for a follower: the lines kept when it starts, plus
     * as many new ones. A follower that doesn't read never holds more than that.
     */
    private static final int FOLLOWER_CAPACITY = 2 * CAPACITY;

    private static final ApplicationLogs INSTANCE = new ApplicationLogs();

    private final Deque<LogLine> lines = new ArrayDeque<>();

    private final List<Follower> followers = new ArrayList<>();

    private volatile boolean capturing;

    ApplicationLogs() {}

    public static ApplicationLogs get() {
        return INSTANCE;
    }

    public boolean isCapturing() {
        return this.capturing;
    }

    /**
     * Called each time the capture starts, which is once per run of the application. From
     * the second time on, a marker is added after the lines of the earlier run.
     */
    synchronized void startCapturing() {
        this.capturing = true;
        if (!this.lines.isEmpty()) {
            add(LogLine.marker("The application was restarted"));
        }
    }

    synchronized void add(LogLine line) {
        this.lines.addLast(line);
        if (this.lines.size() > CAPACITY) {
            this.lines.removeFirst();
        }
        this.followers.forEach(follower -> follower.offer(line));
    }

    /**
     * Passes the lines kept so far to the given consumer, then each new line as it is logged,
     * until the calling thread is interrupted.
     */
    public void follow(Consumer<LogLine> consumer) throws InterruptedException {
        Follower follower = new Follower();
        synchronized (this) {
            follower.queue.addAll(this.lines);
            this.followers.add(follower);
        }
        try {
            while (true) {
                consumer.accept(follower.queue.take());
            }
        } finally {
            synchronized (this) {
                this.followers.remove(follower);
            }
        }
    }

    synchronized List<LogLine> lines() {
        return List.copyOf(this.lines);
    }

    synchronized int followerCount() {
        return this.followers.size();
    }

    /**
     * The lines queued for one follower. A follower that can't keep up misses lines instead
     * of slowing the application down. Once there is room again, it gets a marker that says
     * how many lines it missed, followed by the next line. Lines are only offered while
     * holding the lock of the logs, so only the follower itself makes room in the meantime.
     */
    private static final class Follower {

        private final BlockingQueue<LogLine> queue = new ArrayBlockingQueue<>(FOLLOWER_CAPACITY);

        private int missed;

        void offer(LogLine line) {
            if (this.missed > 0) {
                if (this.queue.remainingCapacity() < 2) {
                    this.missed++;
                    return;
                }
                this.queue.offer(LogLine.marker(missedMessage(this.missed)));
                this.missed = 0;
            }
            if (!this.queue.offer(line)) {
                this.missed++;
            }
        }

        static String missedMessage(int missed) {
            return (missed == 1) ? "1 line was missed because the console fell behind"
                    : "%d lines were missed because the console fell behind".formatted(missed);
        }

    }

}
