package io.github.superveryfastcar.dynamicleaves.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Property;

/**
 * Collects the lines one logger writes while it is open, so a test can
 * count them. Used with try-with-resources: closing it takes the collector
 * off the logger again.
 *
 * <p>It goes through Log4j, which the game logs with. Only lines written
 * while it is open are collected, from every thread (world generation logs
 * from its own threads); a test filters them by what they contain.</p>
 *
 * <p>Log4j can only hang a collector on a logger that has settings of its
 * own, so for a logger without them (any mod's logger) it makes some, and
 * keeps them when the collector is taken off. Until 0.8.4 they stayed, and
 * from then on that logger's lines reached neither the console nor the log
 * file: every test that ran after the one using this class wrote nothing,
 * not even why a check did not hold (the test report still said which
 * check). Closing now takes away settings this class made, so the logger
 * goes back to the game's own settings.</p>
 */
final class LogLines implements AutoCloseable {

    /** The logger listened to. */
    private final Logger logger;

    /** The collector added to it. */
    private final AbstractAppender appender;

    /** Whether the logger had settings of its own before (else Log4j made them for the collector, and closing takes them away). */
    private final boolean hadOwnSettings;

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
        this.hadOwnSettings = found.getContext().getConfiguration().getLoggerConfig(loggerName).getName().equals(loggerName);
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

    /** Stops collecting, and gives the logger back the settings it had. */
    @Override
    public void close() {
        logger.removeAppender(appender);
        appender.stop();
        if (!hadOwnSettings) {
            Configuration config = logger.getContext().getConfiguration();
            config.removeLogger(logger.getName());
            logger.getContext().updateLoggers();
        }
    }
}
