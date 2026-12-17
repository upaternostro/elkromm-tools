package org.paternostro.elkromm.tools;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.invoke.MethodHandles;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.EnumSet;
import java.util.Set;

import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.CommandLineParser;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Option;
import org.apache.commons.cli.OptionGroup;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;
import org.apache.commons.cli.help.HelpFormatter;
import org.apache.commons.cli.help.TextHelpAppendable;
import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.tools.model.Model;
import org.paternostro.elkromm.tools.model.actions.ModelActionFactory;
import org.paternostro.elkromm.tools.model.actions.ModelReader;
import org.paternostro.elkromm.tools.model.actions.ModelWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Command line tool that copies the configuration of an Elkron MP-508 panel to one or more
 * outputs: files, or another live panel.
 * <p>
 * The source is either a Hi-Connect export file ({@code -f}, or {@code -f -} for standard
 * input) or a live panel reached over the LAN ({@code -h}); the two are mutually exclusive.
 * A file given with {@code -f} must be a Hi-Connect export: reading JSON is not implemented yet.
 * <p>
 * At least one output must be requested, and each of them receives the whole model:
 * <ul>
 * <li>{@code -X}: a Hi-Connect export file ({@link Medium#EXPORT})</li>
 * <li>{@code -J}: a pretty-printed JSON file ({@link Medium#JSON})</li>
 * <li>{@code -E}: a properties file in the format used by the elkromm emulator
 * ({@link Medium#PROPERTIES})</li>
 * <li>{@code -S}: a plain-text dump of the configuration objects ({@link Medium#TO_STRING}),
 * meant for debugging</li>
 * <li>{@code -H}: a live panel ({@link Medium#PANEL}), whose configuration is replaced</li>
 * </ul>
 * Use {@code -} as file name to write to standard output, at most once per run.
 * <p>
 * With {@code -h}, the options {@code -p} (TCP port, default {@value Config#D_PORT}) and
 * {@code -t} (technician user PIN) are accepted; if the PIN is not given it is taken from the
 * environment variable {@value #ENV_PIN_NAME} and, failing that, asked on the console. Both
 * options are rejected when reading from a file. The settings of the connection (timeouts,
 * keep alive) can be given with {@code -o}, see {@link ConnectionOptions}; the same options are
 * rejected when reading from a file.
 * <p>
 * The plant code in the model, and so in the outputs, is the one of the source: the code used to
 * log in when it is a panel, the one in the file when it is an export, which holds only its first
 * four digits. {@code -c} sets it (and completes the one of an export), and {@code -C} replaces it
 * in every output, whatever the destination. In the same way {@code -T} sets the technician user
 * PIN that the emulator properties hold: the PIN of the source is never saved.
 * <p>
 * With {@code -H}, the options {@code -P} (TCP port), {@code -O} (settings of the connection, like
 * {@code -o}), {@code --backup-dir}, {@code --overwrite-without-asking} and {@code --dry-run}
 * are accepted, and rejected without it; {@code -C} and {@code -T} are also the plant code and the
 * technician user PIN used to log in to the destination panel (the PIN can also come from the
 * environment variable {@value #ENV_DST_PIN_NAME}, or from the console). Before anything is written
 * the destination panel is checked (see
 * {@link org.paternostro.elkromm.tools.model.actions.PanelWriter#verify(Model)}), its
 * configuration is saved in a backup file, readable only by its owner, in the directory given
 * with {@code --backup-dir} (by default {@code ~/.elkromm/backups}), and the user is asked to
 * confirm. Without {@code --overwrite-without-asking} a console is needed for the confirmation:
 * when there is none, the tool stops before connecting to the panel. With {@code --dry-run} the
 * panel is checked and its backup is saved, but nothing is written to it and no confirmation
 * (nor console) is needed; the outputs to files are written as usual.
 * <p>
 * {@code -L} sets the amount of data in the outputs: {@code 0} or {@link Level#NO_CREDENTIALS} leaves
 * out the users and the keys, so that they are not in the files and a destination panel keeps its
 * own, {@code 1} or {@link Level#CREDENTIALS} (the default) copies everything. The backup of a
 * destination panel is always complete.
 * <p>
 * With {@code -d} the packets exchanged with the panels are logged; {@code -d all} logs
 * everything at debug level.
 * <p>
 * Exit status: 0 on success; 1 when the arguments are not valid (the usage is printed on standard
 * error; {@code -?} prints it on standard output and exits with status 0); 2 when the source
 * cannot be read, in which case no output is written, or when at least one output cannot be
 * written, a destination panel included: the remaining outputs are still attempted. Failures are
 * logged.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 */
public class CopyConfig {
    /**
     * Logger of this class. Allocate it only after changing log level, otherwise slf4j uses the default level.
     */
    public static Logger  logger;
    
    /**
     * Signature found at the start of a Hi-Connect export file.
     */
    public static final String  MAGIC = "MP508V02";
    /**
     * Name of the environment variable that may hold the technician user PIN for the source panel.
     */
    public static final String  ENV_PIN_NAME = "ELKROMM_PIN";
    /**
     * Name of the environment variable that may hold the technician user PIN for the destination panel.
     */
    public static final String  ENV_DST_PIN_NAME = "ELKROMM_DST_PIN";

    /**
     * Exit status when everything went well.
     */
    public static final int     EXIT_STATUS_OK = 0;
    /**
     * Exit status when the command line arguments are not valid.
     */
    public static final int     EXIT_STATUS_WRONG_PARAM = 1;
    /**
     * Exit status when the source cannot be read or an output cannot be written.
     */
    public static final int     EXIT_STATUS_IO_ERROR = 2;

    /** Credential level */
    public enum Level {
        /** Level of the data without credentials: the users and the keys are left out. */
        NO_CREDENTIALS(0),
        /** Level of the complete data: also the users and the keys, which is the default. */
        CREDENTIALS(1) //,
        /* Reserved */
        /* ENABLING(2) */;

        private int value;

        Level(int value) {
            this.value = value;
        }

        /**
         * Returns the raw value of this level.
         *
         * @return the raw value
         */
        public int getValue()
        {
            return value;
        }

        /**
         * Looks up the {@code Level} matching a raw value.
         *
         * @param value the raw value to look up
         * @return the matching level, or {@code null} if none matches
         */
        public static Level valueOf(int value) {
            Level  retval = null;

            for (Level pivot : Level.values()) {
                if (pivot.getValue() == value) {
                    retval = pivot;
                    break;
                }
            }

            return retval;
        }
    }

    // Command line options
    private static final String EXPORT_LONGOPT = "export";
    private static final String JSON_LONGOPT = "json";
    private static final String EMULATOR_LONGOPT = "emulator";
    private static final String TO_STRING_LONGOPT = "to-string";
    private static final String DST_HOST_LONGOPT = "dst-host";

    private static final Option CMDLINE_OPT_HELP = Option.builder("?")
                            .longOpt("help")
                            .desc("prints this help and exits")
                            .get();
    private static final Option CMDLINE_OPT_FILE = Option.builder("f")
                            .longOpt("file")
                            .hasArg()
                            .desc("file to read (use \"-\" to read from standard input)")
                            .type(FileInputStream.class)
                            .get();
    private static final Option CMDLINE_OPT_HOST = Option.builder("h")
                            .longOpt("host")
                            .hasArg()
                            .desc("IP address or hostname of the panel")
                            .get();
    private static final Option CMDLINE_OPT_PLANT_CODE = Option.builder("c")
                            .longOpt("plant-code")
                            .hasArg()
                            .desc("plant code of the source panel, or the one to complete the first four digits an export holds (default: " + Config.D_PLANT_CODE + " for a panel)")
                            .type(Integer.class)
                            .get();
    private static final Option CMDLINE_OPT_PORT = Option.builder("p")
                            .longOpt("port")
                            .hasArg()
                            .type(Integer.class)
                            .desc("TCP port of the panel (default: " + Config.D_PORT + ")")
                            .get();
    private static final Option CMDLINE_OPT_TECH_PIN = Option.builder("t")
                            .longOpt("tech-pin")
                            .hasArg()
                            .desc("technician user PIN (if omitted, read from env " + ENV_PIN_NAME + " or prompted, default " + Config.D_TECHNICAL_CODE + ")")
                            .type(Integer.class)
                            .get();
    private static final Option CMDLINE_OPT_CONNECTION_OPTS = Option.builder("o")
                            .longOpt("connection-options")
                            .hasArg()
                            .desc("source panel " + ConnectionOptions.DESCRIPTION)
                            .get();
    private static final Option CMDLINE_OPT_EXPORT = Option.builder("X")
                            .longOpt(EXPORT_LONGOPT)
                            .hasArg()
                            .desc("file to write (use \"-\" to write to standard output)")
                            .type(File.class)
                            .get();
    private static final Option CMDLINE_OPT_JSON = Option.builder("J")
                            .longOpt(JSON_LONGOPT)
                            .hasArg()
                            .desc("JSON file to write (use \"-\" to write to standard output)")
                            .type(File.class)
                            .get();
    private static final Option CMDLINE_OPT_EMU_PROPS = Option.builder("E")
                            .longOpt(EMULATOR_LONGOPT)
                            .hasArg()
                            .desc("properties file to write (use \"-\" to write to standard output)")
                            .type(File.class)
                            .get();
    private static final Option CMDLINE_OPT_TO_STRING = Option.builder("S")
                            .longOpt(TO_STRING_LONGOPT)
                            .hasArg()
                            .desc("file to write DTOs toString() methods (use \"-\" to write to standard output)")
                            .type(File.class)
                            .get();
    private static final Option CMDLINE_OPT_DST_HOST = Option.builder("H")
                            .longOpt(DST_HOST_LONGOPT)
                            .hasArg()
                            .desc("IP address or hostname of the destination panel")
                            .get();
    private static final Option CMDLINE_OPT_DST_PORT = Option.builder("P")
                            .longOpt("dst-port")
                            .hasArg()
                            .type(Integer.class)
                            .desc("TCP port of the destination panel (default: " + Config.D_PORT + ")")
                            .get();
    private static final Option CMDLINE_OPT_DST_PLANT_CODE = Option.builder("C")
                            .longOpt("dst-plant-code")
                            .hasArg()
                            .desc("plant code of the destination: it replaces the one of the source in every output, and logs in to the destination panel (default for the panel: " + Config.D_PLANT_CODE + ")")
                            .type(Integer.class)
                            .get();
    private static final Option CMDLINE_OPT_DST_TECH_PIN = Option.builder("T")
                            .longOpt("dst-tech-pin")
                            .hasArg()
                            .desc("technician user PIN of the destination: it is written to the emulator properties, and logs in to the destination panel (if omitted, the panel PIN is read from env " + ENV_DST_PIN_NAME + " or prompted, default " + Config.D_TECHNICAL_CODE + ")")
                            .type(Integer.class)
                            .get();
    private static final Option CMDLINE_OPT_DST_CONNECTION_OPTS = Option.builder("O")
                            .longOpt("dst-connection-options")
                            .hasArg()
                            .desc("destination panel " + ConnectionOptions.DESCRIPTION)
                            .get();
    private static final Option CMDLINE_OPT_LEVEL = Option.builder("L")
                            .longOpt("level")
                            .hasArg()
                            .desc("amount of data copied to the outputs: " + Level.NO_CREDENTIALS + " or " + Level.NO_CREDENTIALS.getValue() + " = no credentials (users and keys are left out), "
                                    + Level.CREDENTIALS + " or " + Level.CREDENTIALS.getValue() + " = everything (default); the backup of a destination panel is always complete")
                            .type(Integer.class)
                            .get();
    private static final Option CMDLINE_OPT_DEBUG = Option.builder("d")
                            .longOpt("debug")
                            .hasArg().optionalArg(true)
                            .desc("debug packet read/write")
                            .get();
    private static final Option CMDLINE_OPT_DST_OVERWRITE = Option.builder()
                            .longOpt("overwrite-without-asking")
                            .desc("do not ask for confirmation before overwriting destination panel config (WARNING! DESTRUCTIVE OPERATION! YOU HAVE BEEN WARNED, DO NOT BLAME ME!)")
                            .get();
    private static final Option CMDLINE_OPT_DST_BACKUP_DIR = Option.builder()
                            .longOpt("backup-dir")
                            .hasArg()
                            .desc("backup directory")
                            .type(Path.class)
                            .get();
    private static final Option CMDLINE_OPT_DRY_RUN = Option.builder()
                            .longOpt("dry-run")
                            .desc("do not write anything to the panel, just verify & backup")
                            .get();

    /**
     * Resource manager to cleanup source stream/connection
     */
    private static final class Source implements AutoCloseable {
        final ModelReader reader;
        private final ElkrommFacade facade;  // null when reading a file
        private final InputStream   is;      // null when reading a panel, or standard input

        Source(ModelReader reader, ElkrommFacade facade, InputStream is) { 
            this.reader = reader;
            this.facade = facade;
            this.is     = is;
         }

        @Override
        public void close() throws ElkrommException, IOException {
            try {
                if (facade != null) facade.close();      // logout + disconnect
            } finally {
                if (is != null) is.close();
            }
        }
    }

    /**
     * Resource manager to cleanup destination stream/connection
     */
    private static final class Destination implements AutoCloseable {
        final ModelWriter writer;
        private final ElkrommFacade facade;  // null when writing a file
        private final OutputStream  os;      // null when writing a panel, or standard output

        Destination(ModelWriter writer, ElkrommFacade facade, OutputStream os) { 
            this.writer = writer;
            this.facade = facade;
            this.os     = os;
         }

        @Override
        public void close() throws ElkrommException, IOException {
            try {
                if (facade != null) facade.close();      // logout + disconnect
            } finally {
                if (os != null) {
                    try {
                        os.flush();
                    } finally {
                        os.close();
                    }
                }
            }
        }
    }

    /**
     * Entry point of the tool.
     * <p>
     * Failures while reading the source or writing an output are logged and not thrown; see the
     * description of this class for the exit status.
     *
     * @param args command line arguments, see the description of this class
     * @throws IOException if the usage cannot be printed
     */
    public static void main(String[] args) throws IOException
    {
        int                 status = EXIT_STATUS_OK;
        Options             options = new Options();

        // source options group (mutually exclusive)
        OptionGroup         optionGroup = new OptionGroup();

        optionGroup.addOption(CMDLINE_OPT_HELP)
                    .addOption(CMDLINE_OPT_FILE)
                    .addOption(CMDLINE_OPT_HOST)
                    .setRequired(true);
        options.addOptionGroup(optionGroup);

        // panel parameters: port
        options.addOption(CMDLINE_OPT_PORT);

        // plant code
        options.addOption(CMDLINE_OPT_PLANT_CODE);

        // panel parameters: PIN
        options.addOption(CMDLINE_OPT_TECH_PIN);

        // panel parameters: connection options
        options.addOption(CMDLINE_OPT_CONNECTION_OPTS);

        // outputs
        options.addOption(CMDLINE_OPT_EXPORT)
                .addOption(CMDLINE_OPT_JSON)
                .addOption(CMDLINE_OPT_EMU_PROPS)
                .addOption(CMDLINE_OPT_TO_STRING)
                .addOption(CMDLINE_OPT_DST_HOST);

        // destination panel parameters
        options.addOption(CMDLINE_OPT_DST_PORT)
                .addOption(CMDLINE_OPT_DST_PLANT_CODE)
                .addOption(CMDLINE_OPT_DST_TECH_PIN)
                .addOption(CMDLINE_OPT_DST_CONNECTION_OPTS)
                .addOption(CMDLINE_OPT_DST_OVERWRITE)
                .addOption(CMDLINE_OPT_DST_BACKUP_DIR)
                .addOption(CMDLINE_OPT_DRY_RUN);

        // credential output level
        options.addOption(CMDLINE_OPT_LEVEL);

        // debug (log packet dumps)
        options.addOption(CMDLINE_OPT_DEBUG);

        CommandLineParser   parser = new DefaultParser();
        CommandLine         cmd = null;

        try {
            cmd = parser.parse(options, args);
        } catch (ParseException e) {
            setupLogger();
            logger.error("Error parsing parameters", e);
            printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
        }

        if (cmd.hasOption(CMDLINE_OPT_HELP)) {
            printHelpAndExit(options, 0, null);
        }

        if (cmd.hasOption(CMDLINE_OPT_DEBUG)) {
            // Quick&dirty hack to print packets' hex dumps
            if ("all".equalsIgnoreCase(cmd.getOptionValue(CMDLINE_OPT_DEBUG))) {
                System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "debug");
            } else {
                System.setProperty("org.slf4j.simpleLogger.log.org.paternostro.elkromm.packet.ElkrommPacket", "debug");
            }
        }

        setupLogger();

        Option[]            outputs = { CMDLINE_OPT_EXPORT, CMDLINE_OPT_JSON, CMDLINE_OPT_EMU_PROPS, CMDLINE_OPT_TO_STRING, CMDLINE_OPT_DST_HOST };
        int                 outputCount = 0;
        int                 stdoutUsage = 0;

        for (Option o : outputs) {
            if (cmd.hasOption(o)) {
                outputCount++;

                if (o == CMDLINE_OPT_DST_HOST) continue;

                if ("-".equals(cmd.getOptionValue(o))) {
                    stdoutUsage++;
                }
            }
        }

        if (outputCount == 0) {
            logger.error("No output specified");
            printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "No output specified");
        }

        if (stdoutUsage > 1) {
            logger.error("Cannot use standard output more than once");
            printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Cannot use standard output more than once");
        }

        int                 plantCode = parsePlantCode(cmd, options, CMDLINE_OPT_PLANT_CODE, "plant code");
        int                 dstPlantCode = parsePlantCode(cmd, options, CMDLINE_OPT_DST_PLANT_CODE, "destination plant code");
        int                 dstPin = parsePin(cmd, options, CMDLINE_OPT_DST_TECH_PIN, "destination PIN");
        Level               level = parseLevel(cmd, options);

        if (!cmd.hasOption(CMDLINE_OPT_DST_HOST)) {
            Option[] illegalOptions = {CMDLINE_OPT_DST_PORT, CMDLINE_OPT_DST_CONNECTION_OPTS, CMDLINE_OPT_DST_OVERWRITE, CMDLINE_OPT_DST_BACKUP_DIR, CMDLINE_OPT_DRY_RUN};

            for (Option o : illegalOptions) {
                if (cmd.hasOption(o)) {
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "--" + o.getLongOpt() + " requires --" + CMDLINE_OPT_DST_HOST.getLongOpt());
                }
            }
        }

        ConnectionOptions   srcConnOptions = parseConnectionOptions(cmd, options, CMDLINE_OPT_CONNECTION_OPTS);
        ConnectionOptions   dstConnOptions = parseConnectionOptions(cmd, options, CMDLINE_OPT_DST_CONNECTION_OPTS);
        Model               model = null;

        try (Source src = openSource(cmd, options, plantCode, srcConnOptions)) {
            model = src.reader.read(); // se l'input non è da host (sto leggendo un file o stdin) e questa read fallisce, forse l'input è JSON e non export binario

            // from a panel it is the code used to log in; from an export, which holds only the first
            // four digits of the code, it completes them, but only if the user gave it
            if (cmd.hasOption(CMDLINE_OPT_HOST) || cmd.hasOption(CMDLINE_OPT_PLANT_CODE)) {
                model.plantCode = plantCode;
            }
        } catch (Exception e) {
            logger.error("Cannot read source", e);
            status = EXIT_STATUS_IO_ERROR;
        }

        if (model != null) {
            applyLevel(model, level);

            if (cmd.hasOption(CMDLINE_OPT_DST_PLANT_CODE)) {
                model.plantCode = dstPlantCode;
            }

            if (cmd.hasOption(CMDLINE_OPT_DST_TECH_PIN)) {
                model.technicalPin = dstPin;
            }

            if (cmd.hasOption(CMDLINE_OPT_FILE) && !cmd.hasOption(CMDLINE_OPT_PLANT_CODE) && !cmd.hasOption(CMDLINE_OPT_DST_PLANT_CODE)
                    && (cmd.hasOption(CMDLINE_OPT_JSON) || cmd.hasOption(CMDLINE_OPT_EMU_PROPS))) {
                logger.warn("Plant code only partially known (an export holds just its first four digits): use --"
                        + CMDLINE_OPT_PLANT_CODE.getLongOpt() + " or --" + CMDLINE_OPT_DST_PLANT_CODE.getLongOpt() + " to complete it");
            }

            for (Option o : outputs) {
                if (cmd.hasOption(o)) {
                    try (Destination dest = openDestination(cmd, options, o, model, dstConnOptions)) {
                        if (o != CMDLINE_OPT_DST_HOST || !cmd.hasOption(CMDLINE_OPT_DRY_RUN)) dest.writer.write(model);
                    } catch (Exception e) {
                        logger.error("Cannot write destination --" + o.getLongOpt(), e);
                        status = EXIT_STATUS_IO_ERROR;
                    }
                }
            }
        }

        if (status == EXIT_STATUS_OK && cmd.hasOption(CMDLINE_OPT_DRY_RUN)) {
            logger.info("Dry run, no data written to the panel");

            if (System.console() != null) {
                System.console().printf("Dry run, no data written to the panel\n");
            }
        }

        System.exit(status);
    }

    private static void setupLogger()
    {
        logger = LoggerFactory.getLogger(CopyConfig.class);
    }

    /**
     * Parses a plant code option, checking its range.
     *
     * @return the plant code, or the emulator default one if the option is not present
     */
    private static int parsePlantCode(CommandLine cmd, Options options, Option option, String what) throws IOException
    {
        int retval = Integer.parseInt(Config.D_PLANT_CODE);

        if (cmd.hasOption(option)) {
            try {
                retval = cmd.getParsedOptionValue(option);
            } catch (ParseException e) {
                logger.error("Error parsing --" + option.getLongOpt() + " parameter", e);
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
            }

            if (retval < 0 || retval > 99999999) {
                logger.error("Wrong " + what + " specified, expected between 00000000 and 99999999");
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Wrong " + what + " specified, expected between 00000000 and 99999999");
            }
        }

        return retval;
    }

    /**
     * Parses a technician user PIN option, checking its range.
     *
     * @return the PIN, or -1 if the option is not present
     */
    private static int parsePin(CommandLine cmd, Options options, Option option, String what) throws IOException
    {
        int retval = -1;

        if (cmd.hasOption(option)) {
            try {
                retval = cmd.getParsedOptionValue(option);
            } catch (ParseException e) {
                logger.error("Error parsing --" + option.getLongOpt() + " parameter", e);
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
            }

            if (retval < 0 || retval > 999999) {
                logger.error("Wrong " + what + " specified, expected between 000000 and 999999");
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Wrong " + what + " specified, expected between 000000 and 999999");
            }
        }

        return retval;
    }

    /**
     * Parses the level option.
     *
     * @return the level, or {@link #LEVEL_CREDENTIALS} if the option is not present
     */
    private static Level parseLevel(CommandLine cmd, Options options) throws IOException
    {
        Level retval = Level.CREDENTIALS;

        if (cmd.hasOption(CMDLINE_OPT_LEVEL)) {
            try {
                retval = Level.valueOf(cmd.getOptionValue(CMDLINE_OPT_LEVEL).toUpperCase());
            } catch (IllegalArgumentException e) {
                try {
                    // an int, so that valueOf(int) is chosen: with a generic result the compiler picks Enum.valueOf(String)
                    retval = Level.valueOf((int)cmd.getParsedOptionValue(CMDLINE_OPT_LEVEL));
                } catch (ParseException e2) {
                    logger.error("Error parsing --" + CMDLINE_OPT_LEVEL.getLongOpt() + " parameter", e2);
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e2.getMessage());
                }
            }

            if (retval == null) {
                logger.error("Wrong level specified, expected " + Level.NO_CREDENTIALS + " or " + Level.NO_CREDENTIALS.getValue() + " (no credentials), " + Level.CREDENTIALS + " or " + Level.CREDENTIALS.getValue() + " (everything)");
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Wrong level specified, expected " + Level.NO_CREDENTIALS + " or " + Level.NO_CREDENTIALS.getValue() + " (no credentials), " + Level.CREDENTIALS + " or " + Level.CREDENTIALS.getValue() + " (everything)");
            }
        }

        return retval;
    }

    /**
     * Removes from the model what the level leaves out: at {@link Level#NO_CREDENTIALS} the users
     * and the keys, so that no output has them and a destination panel keeps its own.
     *
     * @param model the model to change
     * @param level the level
     */
    static void applyLevel(Model model, Level level)
    {
        if (level == Level.NO_CREDENTIALS) {
            model.users = null;
            model.keys = null;
        }
    }

    private static ConnectionOptions parseConnectionOptions(CommandLine cmd, Options options, Option option) throws IOException
    {
        if (!cmd.hasOption(option)) {
            return ConnectionOptions.defaults();
        }

        try {
            return ConnectionOptions.parse(cmd.getOptionValue(option));
        } catch (IllegalArgumentException e) {
            logger.error("Error parsing --" + option.getLongOpt() + " parameter: " + e.getMessage());
            printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Error parsing --" + option.getLongOpt() + " parameter: " + e.getMessage());

            return null; // not reached, printHelpAndExit() exits
        }
    }

    private static Source openSource(CommandLine cmd, Options options, int plantCode, ConnectionOptions connectionOptions) throws IOException, ElkrommException
    {
        ModelActionFactory  maf = ModelActionFactory.getFactory();
        ModelReader         reader;
        ElkrommFacade       facade = null;
        InputStream         is = null;

        if (cmd.hasOption(CMDLINE_OPT_HOST)) {
            // modalità connessione diretta: --pin è l'unico davvero obbligatorio
            // (o ricavabile da env/prompt), --port ha il default
            int pin = -1;

            if (cmd.hasOption(CMDLINE_OPT_TECH_PIN)) {
                try {
                    pin = cmd.getParsedOptionValue(CMDLINE_OPT_TECH_PIN);
                } catch (ParseException e) {
                    logger.error("Error parsing --" + CMDLINE_OPT_TECH_PIN.getLongOpt() + " parameter", e);
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
                }
            } else {
                try {
                    pin = Integer.parseInt(System.getenv(ENV_PIN_NAME));
                } catch (Exception e) {
                    logger.debug("Error reading PIN from env var " + ENV_PIN_NAME, e);

                    if (System.console() != null) {
                        System.console().printf("Insert technical user PIN for source host [" + Config.D_TECHNICAL_CODE + "]: ");

                        char[]  insertedPin = System.console().readPassword();

                        if (insertedPin != null) {
                            String  stringPin = new String(insertedPin);

                            if (!"".equals(stringPin)) {
                                try {
                                    pin = Integer.parseInt(new String(insertedPin));
                                } catch (Exception e2) {
                                    logger.debug("Error reading PIN from console, using default", e2);
                                }
                            }
                        }
                    }

                    if (pin == -1) {
                        logger.debug("Using default PIN");
                        pin = Integer.parseInt(Config.D_TECHNICAL_CODE);
                    }
                }
            }

            if (pin < 0 || pin > 999999) {
                logger.error("Wrong source PIN specified, expected between 000000 and 999999");
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Wrong source PIN specified, expected between 000000 and 999999");
            }

            int portNum = Integer.parseInt(Config.D_PORT);

            if (cmd.hasOption(CMDLINE_OPT_PORT)) {
                try {
                    portNum = cmd.getParsedOptionValue(CMDLINE_OPT_PORT);
                } catch (ParseException e) {
                    logger.error("Error parsing --" + CMDLINE_OPT_PORT.getLongOpt() + " parameter", e);
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
                }
            }

            if (portNum < 1 || portNum > 65535) {
                logger.error("Wrong source port number specified, expected between 1 and 65535");
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Wrong source port number specified, expected between 1 and 65535");
            }

            facade = ElkrommFactory.getFactory()
                                    .getElkrommFacade(
                                        InetAddress.getByName(cmd.getOptionValue(CMDLINE_OPT_HOST)), 
                                        portNum, 
                                        plantCode,
                                        connectionOptions.getConnectTimeout()
                                    );

            try {
                logger.debug("Source connection options: {}", connectionOptions);

                connectionOptions.apply(facade);
                facade.connect();
                facade.login(plantCode, pin);
                reader = maf.getReader(Medium.PANEL, facade);
            } catch (Throwable t) {
                try { facade.close(); } catch (Throwable t2) { t.addSuppressed(t2); }
                throw t;
            }
        } else {
            // modalità file: host/port/pin non hanno senso
            Option[] illegalOptions = {CMDLINE_OPT_PORT, CMDLINE_OPT_TECH_PIN, CMDLINE_OPT_CONNECTION_OPTS};

            for (Option o : illegalOptions) {
                if (cmd.hasOption(o)) {
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "--" + o.getLongOpt() + " requires --" + CMDLINE_OPT_HOST.getLongOpt());
                }
            }

            if ("-".equals(cmd.getOptionValue(CMDLINE_OPT_FILE))) {
                is = System.in;
            } else {
                try {
                    is = cmd.getParsedOptionValue(CMDLINE_OPT_FILE);
                } catch (ParseException e) {
                    logger.error("Error parsing --" + CMDLINE_OPT_FILE.getLongOpt() + " parameter", e);
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
                }
            }

            reader = maf.getReader(Medium.EXPORT, is);

            if ("-".equals(cmd.getOptionValue(CMDLINE_OPT_FILE))) {
                // nel caso di stdin passo null a Source in modo che non venga chiuso (intanto Reader ha già memorizzato lo stream)
                is = null;
            }
        }

        return new Source(reader, facade, is);
    }

    private static Destination openDestination(CommandLine cmd, Options options, Option o, Model model, ConnectionOptions connectionOptions) throws FileNotFoundException, IOException, ElkrommException, ParseException
    {
        ModelActionFactory  maf = ModelActionFactory.getFactory();
        ModelWriter         writer = null;
        ElkrommFacade       facade = null;
        OutputStream        os = null;
        Path                backupFile = null;

        if (o == CMDLINE_OPT_DST_HOST) {
            int plantCode = parsePlantCode(cmd, options, CMDLINE_OPT_DST_PLANT_CODE, "destination plant code");
            int pin = parsePin(cmd, options, CMDLINE_OPT_DST_TECH_PIN, "destination PIN");

            if (pin == -1) {
                try {
                    pin = Integer.parseInt(System.getenv(ENV_DST_PIN_NAME));
                } catch (Exception e) {
                    logger.debug("Error reading PIN from env var " + ENV_DST_PIN_NAME, e);

                    if (System.console() != null) {
                        System.console().printf("Insert technical user PIN for destination host [" + Config.D_TECHNICAL_CODE + "]: ");

                        char[]  insertedPin = System.console().readPassword();

                        if (insertedPin != null) {
                            String  stringPin = new String(insertedPin);

                            if (!"".equals(stringPin)) {
                                try {
                                    pin = Integer.parseInt(new String(insertedPin));
                                } catch (Exception e2) {
                                    logger.debug("Error reading destination PIN from console, using default", e2);
                                }
                            }
                        }
                    }

                    if (pin == -1) {
                        logger.debug("Using default destination PIN");
                        pin = Integer.parseInt(Config.D_TECHNICAL_CODE);
                    }
                }
            }

            if (pin < 0 || pin > 999999) {
                logger.error("Wrong destination PIN specified, expected between 000000 and 999999");
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Wrong destination PIN specified, expected between 000000 and 999999");
            }

            int portNum = Integer.parseInt(Config.D_PORT);

            if (cmd.hasOption(CMDLINE_OPT_DST_PORT)) {
                try {
                    portNum = cmd.getParsedOptionValue(CMDLINE_OPT_DST_PORT);
                } catch (ParseException e) {
                    logger.error("Error parsing --" + CMDLINE_OPT_DST_PORT.getLongOpt() + " parameter", e);
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
                }
            }

            if (portNum < 1 || portNum > 65535) {
                logger.error("Wrong destination port number specified, expected between 1 and 65535");
                printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "Wrong destination port number specified, expected between 1 and 65535");
            }

            if (!cmd.hasOption(CMDLINE_OPT_DST_OVERWRITE) && !cmd.hasOption(CMDLINE_OPT_DRY_RUN)) {
                if (System.console() == null) {
                    // system console unavailable, bailing out
                    logger.error("System console unavailable, cannot ask confirmation, missing --" + CMDLINE_OPT_DST_OVERWRITE.getLongOpt() + " option?");
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, "System console unavailable, cannot ask confirmation, missing --" + CMDLINE_OPT_DST_OVERWRITE.getLongOpt() + " option?");
                }
            }

            facade = ElkrommFactory.getFactory()
                                    .getElkrommFacade(
                                        InetAddress.getByName(cmd.getOptionValue(CMDLINE_OPT_DST_HOST)),
                                        portNum,
                                        plantCode,
                                        connectionOptions.getConnectTimeout()
                                    );

            try {
                logger.debug("Destination connection options: {}", connectionOptions);

                connectionOptions.apply(facade);
                facade.connect();
                facade.login(plantCode, pin);

                writer = maf.getWriter(Medium.PANEL, facade);
                writer.verify(model);

                // Backup panel config before writing
                ModelReader     reader = maf.getReader(Medium.PANEL, facade);
                Model           backup = reader.read();

                backupFile = (cmd.hasOption(CMDLINE_OPT_DST_BACKUP_DIR) ?
                                (Path)cmd.getParsedOptionValue(CMDLINE_OPT_DST_BACKUP_DIR) :
                                Paths.get(System.getProperty("user.home"), ".elkromm", "backups")
                            ).toAbsolutePath().resolve(
                                String.format(
                                    "%s-before-restore-%s.cfg",
                                    cmd.getOptionValue(CMDLINE_OPT_DST_HOST).replaceAll("[^A-Za-z0-9._-]", "_"),
                                    new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date())
                                )
                            );

                boolean         dirCreated = Files.notExists(backupFile.getParent());
                boolean         fileCreated = false;
                Path            backupDir = Files.createDirectories(backupFile.getParent());

                if (dirCreated) restrictToOwner(backupDir);

                try (OutputStream backupOS = Files.newOutputStream(backupFile, StandardOpenOption.CREATE_NEW)) {
                    fileCreated = true;
                    restrictToOwner(backupFile);

                    ModelWriter backupWriter = maf.getWriter(Medium.EXPORT, backupOS);

                    backupWriter.write(backup);
                    logger.info("Backup saved to {}", backupFile);

                    if (System.console() != null) {
                        System.console().printf("Backup saved to %s\n", backupFile);
                    }
                } catch (Throwable t) {
                    if (fileCreated) Files.deleteIfExists(backupFile);
                    throw t;
                }

                for (String warning : writer.getWarnings()) {
                    logger.warn(warning);
                    if (System.console() != null) System.console().printf("Warning: %s\n", warning);
                }

                if (!cmd.hasOption(CMDLINE_OPT_DST_OVERWRITE) && !cmd.hasOption(CMDLINE_OPT_DRY_RUN)) {
                    System.console().printf("Confirm destination host (" + plantCode + "@" + cmd.getOptionValue(CMDLINE_OPT_DST_HOST) + ":" + portNum  + ") overwrite [y/N]: ");

                    if (!"y".equalsIgnoreCase(System.console().readLine())) {
                        logger.warn("No confirmation, bailing out");
                        System.console().printf("No confirmation, bailing out\n");
                        throw new ElkrommException("No confirmation, bailing out");
                    }
                }
            } catch (Throwable t) {
                try { facade.close(); } catch (Throwable t2) { t.addSuppressed(t2); }
                throw t;
            }
        } else {
            if ("-".equals(cmd.getOptionValue(o))) {
                os = System.out;
            } else {
                try {
                    os = new FileOutputStream((File)cmd.getParsedOptionValue(o));
                } catch (ParseException e) {
                    logger.error("Error parsing --" + o.getLongOpt() + " parameter", e);
                    printHelpAndExit(options, EXIT_STATUS_WRONG_PARAM, e.getMessage());
                }
            }

            switch (o.getLongOpt()) {
                case EXPORT_LONGOPT:
                    // Scrittura binaria a partire dal modello deserializzato
                    writer = maf.getWriter(Medium.EXPORT, os);
                    break;
                case JSON_LONGOPT:
                    // Scrittura JSON
                    writer = maf.getWriter(Medium.JSON, os);
                    break;
                case EMULATOR_LONGOPT:
                    // Scrittura properties ad uso emulatore
                    writer = maf.getWriter(Medium.PROPERTIES, os);
                    break;
                case TO_STRING_LONGOPT:
                    // Utilizzo DTO.toString()
                    writer = maf.getWriter(Medium.TO_STRING, os);
                    break;
                default:
                    throw new AssertionError("Unhandled output option --" + o.getLongOpt());
            }

            if ("-".equals(cmd.getOptionValue(o))) {
                // nel caso di stdout passo null a Destination in modo che non venga chiuso (intanto Writer ha già memorizzato lo stream)
                os = null;
            }
        }

        return new Destination(writer, facade, os);
    }

    private static void restrictToOwner(Path path)
    {
        PosixFileAttributeView  posix = Files.getFileAttributeView(path, PosixFileAttributeView.class);

        if (posix != null) {
            Set<PosixFilePermission>    desiredPermissions = PosixFilePermissions.fromString(Files.isDirectory(path) ? "rwx------" : "rw-------");

            try {
                posix.setPermissions(desiredPermissions);

                if (posix.readAttributes().permissions().equals(desiredPermissions)) return;
                // else: go on and log the warning
            } catch (IOException e) {
                // go on and log the warning
            }
        }

        AclFileAttributeView    acl = Files.getFileAttributeView(path, AclFileAttributeView.class);

        if (acl != null) {
            try {
                acl.setAcl(Collections.singletonList(AclEntry.newBuilder()
                        .setType(AclEntryType.ALLOW)
                        .setPrincipal(acl.getOwner())
                        .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                        .build()));
                return;
            } catch (IOException e) {
                // go on and log the warning
            }
        }

        logger.warn("Cannot restrict permissions on {}: neither POSIX nor ACL attributes supported, permission error or volume unsupported operation", path);
    }

    // Prints the usage (on standard output for status 0, on standard error otherwise) and terminates the JVM
    private static void printHelpAndExit(Options options, int status, String message) throws IOException {
        PrintStream    ps = status == 0 ? System.out : System.err;

        if (message != null) ps.println(message);
        
        HelpFormatter   formatter = HelpFormatter.builder()
                                                .setShowSince(false)
                                                .setHelpAppendable(new TextHelpAppendable(ps))
                                                .get();
        
        formatter.printHelp(
            MethodHandles.lookup().lookupClass().getSimpleName(), 
            "Copies Elkron MP-508 configuration", 
            options, 
            "Just one between -" + CMDLINE_OPT_EXPORT.getOpt()
                + ", -" + CMDLINE_OPT_JSON.getOpt()
                + ", -" + CMDLINE_OPT_EMU_PROPS.getOpt()
                + " and -" + CMDLINE_OPT_TO_STRING.getOpt()
                + " may be redirected to standard output",
            true
        );
        System.exit(status);
    }
}
