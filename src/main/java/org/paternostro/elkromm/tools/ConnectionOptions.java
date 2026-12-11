package org.paternostro.elkromm.tools;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommFacade;

/**
 * Settings of the connection to a panel, given on the command line as a list of {@code key=value}
 * pairs separated by commas, for instance {@code connect_timeout=10,read_timeout=20s}.
 * <p>
 * The keys are:
 * <ul>
 * <li>{@value #KEY_CONNECT_TIMEOUT}: how long to wait for the connection to be established</li>
 * <li>{@value #KEY_READ_TIMEOUT}: how long to wait for the panel to answer</li>
 * <li>{@value #KEY_KEEP_ALIVE}: {@code true} or {@code false}, to turn the TCP keep alive on or
 * off</li>
 * </ul>
 * A timeout is a number of seconds, or a number followed by {@code s} (seconds) or {@code ms}
 * (milliseconds); zero means no timeout. A key that is not given keeps its default value.
 * <p>
 * Objects of this class are immutable.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 * 
 * @author Anthrop\c Claude Sonnet 5.5
 */
public final class ConnectionOptions
{
    /** Key of the connection timeout. */
    public static final String  KEY_CONNECT_TIMEOUT = "connect_timeout";
    /** Key of the read timeout. */
    public static final String  KEY_READ_TIMEOUT = "read_timeout";
    /** Key of the TCP keep alive. */
    public static final String  KEY_KEEP_ALIVE = "keep_alive";

    /** Default connection timeout, in milliseconds. */
    public static final int     DEFAULT_CONNECT_TIMEOUT = 10000;
    /** Default read timeout, in milliseconds. */
    public static final int     DEFAULT_READ_TIMEOUT = 30000;
    /** Default TCP keep alive. */
    public static final boolean DEFAULT_KEEP_ALIVE = false;

    /** Description of the options, to be used in the help of the command line options. */
    public static final String  DESCRIPTION = "connection options, as comma separated key=value pairs: "
            + KEY_CONNECT_TIMEOUT + " and " + KEY_READ_TIMEOUT
            + " (a number of seconds, or a number followed by s or ms; 0 disables the timeout), "
            + KEY_KEEP_ALIVE + " (true or false); defaults: "
            + KEY_CONNECT_TIMEOUT + "=" + (DEFAULT_CONNECT_TIMEOUT / 1000) + "s,"
            + KEY_READ_TIMEOUT + "=" + (DEFAULT_READ_TIMEOUT / 1000) + "s,"
            + KEY_KEEP_ALIVE + "=" + DEFAULT_KEEP_ALIVE;

    private static final String KEYS = KEY_CONNECT_TIMEOUT + ", " + KEY_READ_TIMEOUT + ", " + KEY_KEEP_ALIVE;

    private final int       connectTimeout;
    private final int       readTimeout;
    private final boolean   keepAlive;

    private ConnectionOptions(int connectTimeout, int readTimeout, boolean keepAlive)
    {
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
        this.keepAlive = keepAlive;
    }

    /**
     * Returns the options with all the default values.
     *
     * @return the default options
     */
    public static ConnectionOptions defaults()
    {
        return new ConnectionOptions(DEFAULT_CONNECT_TIMEOUT, DEFAULT_READ_TIMEOUT, DEFAULT_KEEP_ALIVE);
    }

    /**
     * Parses a list of {@code key=value} pairs separated by commas; the keys that are not in the
     * list keep their default value.
     *
     * @param spec the list of pairs, for instance {@code connect_timeout=10,read_timeout=20}
     * @return the options
     * @throws IllegalArgumentException if the list is empty or malformed, a key is unknown or
     *         repeated, or a value is not valid for its key
     */
    public static ConnectionOptions parse(String spec)
    {
        int         connectTimeout = DEFAULT_CONNECT_TIMEOUT;
        int         readTimeout = DEFAULT_READ_TIMEOUT;
        boolean     keepAlive = DEFAULT_KEEP_ALIVE;

        for (Map.Entry<String, String> entry : parseKeyValues(spec).entrySet()) {
            String  key = entry.getKey();
            String  value = entry.getValue();

            switch (key) {
                case KEY_CONNECT_TIMEOUT:
                    connectTimeout = parseDuration(key, value);
                    break;
                case KEY_READ_TIMEOUT:
                    readTimeout = parseDuration(key, value);
                    break;
                case KEY_KEEP_ALIVE:
                    keepAlive = parseBoolean(key, value);
                    break;
                default:
                    throw new IllegalArgumentException("unknown option \"" + key + "\", expected one of " + KEYS);
            }
        }

        return new ConnectionOptions(connectTimeout, readTimeout, keepAlive);
    }

    /**
     * Splits a list of {@code key=value} pairs separated by commas into a map, in the order they
     * are given. Spaces around keys and values are ignored and keys are converted to lower case.
     *
     * @param spec the list of pairs
     * @return the pairs, by key
     * @throws IllegalArgumentException if the list is empty, an item is not a {@code key=value}
     *         pair with a non empty key and a non empty value, or a key is repeated
     */
    public static Map<String, String> parseKeyValues(String spec)
    {
        Map<String, String> retval = new LinkedHashMap<>();

        if (spec == null || spec.trim().isEmpty()) {
            throw new IllegalArgumentException("empty list of options");
        }

        for (String item : spec.split(",", -1)) {
            int eq = item.indexOf('=');

            if (eq < 0) {
                throw new IllegalArgumentException("expected key=value, found \"" + item.trim() + "\"");
            }

            String  key = item.substring(0, eq).trim().toLowerCase(Locale.ROOT);
            String  value = item.substring(eq + 1).trim();

            if (key.isEmpty()) {
                throw new IllegalArgumentException("missing key in \"" + item.trim() + "\"");
            }

            if (value.isEmpty()) {
                throw new IllegalArgumentException("missing value for option \"" + key + "\"");
            }

            if (retval.put(key, value) != null) {
                throw new IllegalArgumentException("option \"" + key + "\" given more than once");
            }
        }

        return retval;
    }

    private static int parseDuration(String key, String value)
    {
        String  digits = value;
        long    multiplier = 1000;

        if (value.endsWith("ms")) {
            digits = value.substring(0, value.length() - 2);
            multiplier = 1;
        } else if (value.endsWith("s")) {
            digits = value.substring(0, value.length() - 1);
        }

        if (!digits.matches("[0-9]{1,9}")) {
            throw new IllegalArgumentException("option \"" + key + "\": invalid duration \"" + value
                    + "\", expected a number of seconds, or a number followed by s or ms");
        }

        long millis = Long.parseLong(digits) * multiplier;

        if (millis > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("option \"" + key + "\": duration \"" + value + "\" is too large");
        }

        return (int) millis;
    }

    private static boolean parseBoolean(String key, String value)
    {
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }

        if ("false".equalsIgnoreCase(value)) {
            return false;
        }

        throw new IllegalArgumentException("option \"" + key + "\": invalid value \"" + value
                + "\", expected true or false");
    }

    /**
     * Returns the connection timeout.
     *
     * @return the timeout in milliseconds, zero for no timeout
     */
    public int getConnectTimeout()
    {
        return connectTimeout;
    }

    /**
     * Returns the read timeout.
     *
     * @return the timeout in milliseconds, zero for no timeout
     */
    public int getReadTimeout()
    {
        return readTimeout;
    }

    /**
     * Returns the TCP keep alive setting.
     *
     * @return {@code true} if the keep alive is on
     */
    public boolean isKeepAlive()
    {
        return keepAlive;
    }

    /**
     * Applies the read timeout and the keep alive to a facade. The connection timeout is not
     * applied here, as it is a parameter of the creation of the facade: use
     * {@link #getConnectTimeout()}. It can be called before {@link ElkrommFacade#connect()}.
     *
     * @param facade the facade of the panel
     * @throws ElkrommException if a setting cannot be applied
     */
    public void apply(ElkrommFacade facade) throws ElkrommException
    {
        facade.setReadTimeout(readTimeout);
        facade.setKeepAlive(keepAlive);
    }

    @Override
    public String toString()
    {
        return KEY_CONNECT_TIMEOUT + "=" + connectTimeout + "ms,"
                + KEY_READ_TIMEOUT + "=" + readTimeout + "ms,"
                + KEY_KEEP_ALIVE + "=" + keepAlive;
    }
}
