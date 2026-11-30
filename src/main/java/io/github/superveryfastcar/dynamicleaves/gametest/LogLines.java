package io.github.superveryfastcar.dynamicleaves.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * Collects the lines one logger writes while it is open, so a test can
 * count them. Used with try-with-resources: closing it takes the collector
 * off the logger again.
 *
 * <p>It goes through Log4j, which the game logs with. Only lines written
 * while it is open are collected, from every thread (world generation logs
 * from its own threads); a test filters them by what they contain.</p>
 */
final class LogLines implements AutoCloseable {

    /** The logger listened to. */
    private final Logger logger;

    /** The collector added to it. */
    private final AbstractAppender appender;

    /** The lines written so far, as they appear in the log (without time and thread). */
    private final List<String> lines = Collections.synchronizedList(new ArrayList<>());

    /**
     * Starts collecting.
     *
     * @param loggerName the logger's name: for a logger from
     *                   {@code LogUtils.getLogger()}, the class it was made in
     * @throws IllegalStateException if the game does not log with Log4j
     */
    LogLines(String loggerName) {
        if (!(LogManager.getLogger(loggerName) instanceof Logger found)) {
            throw new IllegalStateException("the game does not log with Log4j, the log cannot be read");
        }
        this.logger = found;
        this.appender = new AbstractAppender("dynamicleaves-test-log-" + System.nanoTime(), null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                lines.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        logger.addAppender(appender);
    }

    /** @return the lines collected so far */
    List<String> lines() {
        synchronized (lines) {
            return List.copyOf(lines);
        }
    }

    /**
     * @param part a piece of text
     * @return how many of the collected lines contain it
     */
    long count(String part) {
        return lines().stream().filter(line -> line.contains(part)).count();
    }

    /** Stops collecting. */
    @Override
    public void close() {
        logger.removeAppender(appender);
        appender.stop();
    }
}
