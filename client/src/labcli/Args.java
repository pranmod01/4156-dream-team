// AI-generated (Claude, Claude Opus 5.5), reviewed by Rob
package labcli;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Splits command-line arguments into positional words, {@code --name value}
 * options and {@code --flag} switches. Every option a command reads is
 * checked off, so a mistyped option is reported instead of silently
 * ignored.
 */
public final class Args {

    /** Words that are not options, in order. */
    private final List<String> positional = new ArrayList<>();

    /** Option values by name (without the leading dashes). */
    private final Map<String, String> options = new HashMap<>();

    /** Options a command has asked about. */
    private final Set<String> used = new HashSet<>();

    /**
     * Parses the arguments.
     *
     * @param argv the raw arguments
     * @param switches names of options that take no value, e.g. "offline"
     */
    public Args(final String[] argv, final Set<String> switches) {
        for (int i = 0; i < argv.length; i++) {
            String arg = argv[i];
            if (!arg.startsWith("--") || arg.length() == 2) {
                positional.add(arg);
                continue;
            }
            String name = arg.substring(2);
            String value;
            int eq = name.indexOf('=');
            if (eq >= 0) {
                value = name.substring(eq + 1);
                name = name.substring(0, eq);
            } else if (switches.contains(name)) {
                value = "true";
            } else if (i + 1 < argv.length) {
                value = argv[++i];
            } else {
                throw new UsageException("--" + name + " needs a value.");
            }
            options.put(name, value);
        }
    }

    /**
     * Returns a positional argument.
     *
     * @param index position, counting the command itself as 0
     * @return the word, or null if there is none
     */
    public String positional(final int index) {
        return index < positional.size() ? positional.get(index) : null;
    }

    /**
     * Returns a required positional argument.
     *
     * @param index position, counting the command itself as 0
     * @param what what it is, for the error message
     * @return the word
     */
    public String requirePositional(final int index, final String what) {
        String value = positional(index);
        if (value == null) {
            throw new UsageException("Missing " + what + ".");
        }
        return value;
    }

    /**
     * Returns a required positional argument as a number.
     *
     * @param index position, counting the command itself as 0
     * @param what what it is, for the error message
     * @return the number
     */
    public long requireId(final int index, final String what) {
        String value = requirePositional(index, what);
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new UsageException(what + " must be a number, not '"
                    + value + "'.");
        }
    }

    /**
     * Returns a string option.
     *
     * @param name option name without dashes
     * @return the value, or null if not given
     */
    public String option(final String name) {
        used.add(name);
        return options.get(name);
    }

    /**
     * Returns a whole-number option.
     *
     * @param name option name without dashes
     * @return the value, or null if not given
     */
    public Integer intOption(final String name) {
        String value = option(name);
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException ex) {
            throw new UsageException("--" + name
                    + " must be a whole number, not '" + value + "'.");
        }
    }

    /**
     * Returns a required whole-number option.
     *
     * @param name option name without dashes
     * @return the value
     */
    public int requireInt(final String name) {
        Integer value = intOption(name);
        if (value == null) {
            throw new UsageException("Missing --" + name + ".");
        }
        return value;
    }

    /**
     * Reports whether a switch was given.
     *
     * @param name switch name without dashes
     * @return true if present
     */
    public boolean flag(final String name) {
        return "true".equals(option(name));
    }

    /**
     * Fails if an option was given that the command never read, which
     * usually means a typo such as {@code --memory} for {@code --mem}.
     */
    public void rejectUnknown() {
        for (String name : options.keySet()) {
            if (!used.contains(name)) {
                throw new UsageException("Unknown option --" + name + ".");
            }
        }
    }

    /**
     * A mistake in how the command was typed.
     */
    public static final class UsageException extends RuntimeException {

        /** Serialization version. */
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param message what was wrong
         */
        public UsageException(final String message) {
            super(message);
        }
    }
}
