package org.paternostro.elkromm.tools.model.actions;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommUtils;
import org.paternostro.elkromm.dto.Area;
import org.paternostro.elkromm.dto.C200bParameters;
import org.paternostro.elkromm.dto.Command;
import org.paternostro.elkromm.dto.DayClassCommands.DayClass;
import org.paternostro.elkromm.dto.Expansion;
import org.paternostro.elkromm.dto.Input;
import org.paternostro.elkromm.dto.Input.Configuration;
import org.paternostro.elkromm.dto.Key;
import org.paternostro.elkromm.dto.Keypad;
import org.paternostro.elkromm.dto.Output.Type;
import org.paternostro.elkromm.dto.Partition;
import org.paternostro.elkromm.dto.PhoneNumber;
import org.paternostro.elkromm.dto.Reader;
import org.paternostro.elkromm.dto.User;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.emulator.Config.Weekday;
import org.paternostro.elkromm.tools.model.Model;

/**
 * Writes the properties file understood by the elkromm emulator
 * ({@link org.paternostro.elkromm.tools.Medium#PROPERTIES}).
 * <p>
 * The file holds the whole configuration. Values equal to the emulator defaults are omitted,
 * and unused inputs and outputs are skipped, to keep the file short. The stream is flushed, not
 * closed.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 */
public class PropertiesWriter extends AbstractStreamWriter implements ModelWriter
{
    private enum InputAttribute {
        CONFIGURATION(input -> input.getConfiguration().toString().substring(3)),
        SPECIALIZATION(input -> input.getSpecialization().toString().substring(3)),
        SENSITIVITY(input -> input.getSensitivity().toString().substring(3)),
        FLAGS(input -> Integer.toString(input.getFlags() & 0xFF)),
        VIDEO(input -> input.getVideo().toString().substring(3)),
        PARTITIONS(input -> Integer.toString(ElkrommUtils.packPartitions(input.getAssociatedPartitions()) & 0xFF)),
        NAME(Input::getName),
        DELAY(input -> input.getDelay().toString().substring(3));

        final Function<Input, String> value;

        InputAttribute(Function<Input, String> value) {
            this.value = value;
        }
    }

    private static final class AttributeSettings {
        final String key;
        final String def;

        AttributeSettings(String key, String def) {
            this.key = key;
            this.def = def;
        }
    }

    private static final class InputScope {
        private final Map<InputAttribute, AttributeSettings> settings = new EnumMap<>(InputAttribute.class);

        InputScope with(InputAttribute attribute, String key, String def)
        {
            settings.put(attribute, new AttributeSettings(key, def));
            return this;
        }

        AttributeSettings get(InputAttribute attribute)
        {
            AttributeSettings retval = settings.get(attribute);

            if (retval == null) throw new IllegalStateException("Missing setting for " + attribute);

            return retval;
        }
    }

    private static final InputScope INPUT = new InputScope()
        .with(InputAttribute.CONFIGURATION,     Config.K_INPUT_CONFIGURATION,   Config.D_INPUT_CONFIGURATION)
        .with(InputAttribute.SPECIALIZATION,    Config.K_INPUT_SPECIALIZATION,  Config.D_INPUT_SPECIALIZATION)
        .with(InputAttribute.SENSITIVITY,       Config.K_INPUT_SENSITIVITY,     Config.D_INPUT_SENSITIVITY)
        .with(InputAttribute.FLAGS,             Config.K_INPUT_FLAGS,           Config.D_INPUT_FLAGS)
        .with(InputAttribute.VIDEO,             Config.K_INPUT_VIDEO,           Config.D_INPUT_VIDEO)
        .with(InputAttribute.PARTITIONS,        Config.K_INPUT_PARTITIONS,      Config.D_INPUT_PARTITIONS)
        .with(InputAttribute.NAME,              Config.K_INPUT_NAME,            Config.D_INPUT_NAME)
        .with(InputAttribute.DELAY,             Config.K_INPUT_DELAY,           Config.D_INPUT_DELAY);

    private static final InputScope KEYPAD = new InputScope()
        .with(InputAttribute.CONFIGURATION,     Config.K_KEYPAD_INPUT_CONFIGURATION,   Config.D_KEYPAD_INPUT_CONFIGURATION)
        .with(InputAttribute.SPECIALIZATION,    Config.K_KEYPAD_INPUT_SPECIALIZATION,  Config.D_KEYPAD_INPUT_SPECIALIZATION)
        .with(InputAttribute.SENSITIVITY,       Config.K_KEYPAD_INPUT_SENSITIVITY,     Config.D_KEYPAD_INPUT_SENSITIVITY)
        .with(InputAttribute.FLAGS,             Config.K_KEYPAD_INPUT_FLAGS,           Config.D_KEYPAD_INPUT_FLAGS)
        .with(InputAttribute.VIDEO,             Config.K_KEYPAD_INPUT_VIDEO,           Config.D_KEYPAD_INPUT_VIDEO)
        .with(InputAttribute.PARTITIONS,        Config.K_KEYPAD_INPUT_PARTITIONS,      Config.D_KEYPAD_INPUT_PARTITIONS)
        .with(InputAttribute.NAME,              Config.K_KEYPAD_INPUT_NAME,            Config.D_KEYPAD_INPUT_NAME)
        .with(InputAttribute.DELAY,             Config.K_KEYPAD_INPUT_DELAY,           Config.D_KEYPAD_INPUT_DELAY);

    private static final InputScope READER = new InputScope()
        .with(InputAttribute.CONFIGURATION,     Config.K_READER_INPUT_CONFIGURATION,   Config.D_READER_INPUT_CONFIGURATION)
        .with(InputAttribute.SPECIALIZATION,    Config.K_READER_INPUT_SPECIALIZATION,  Config.D_READER_INPUT_SPECIALIZATION)
        .with(InputAttribute.SENSITIVITY,       Config.K_READER_INPUT_SENSITIVITY,     Config.D_READER_INPUT_SENSITIVITY)
        .with(InputAttribute.FLAGS,             Config.K_READER_INPUT_FLAGS,           Config.D_READER_INPUT_FLAGS)
        .with(InputAttribute.VIDEO,             Config.K_READER_INPUT_VIDEO,           Config.D_READER_INPUT_VIDEO)
        .with(InputAttribute.PARTITIONS,        Config.K_READER_INPUT_PARTITIONS,      Config.D_READER_INPUT_PARTITIONS)
        .with(InputAttribute.NAME,              Config.K_READER_INPUT_NAME,            Config.D_READER_INPUT_NAME)
        .with(InputAttribute.DELAY,             Config.K_READER_INPUT_DELAY,           Config.D_READER_INPUT_DELAY);

    private PrintWriter pw;

    private void printProperty(String key, String value)
    {
        StringBuilder sb = new StringBuilder(key).append('=');

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            if (c == '\\')                  sb.append("\\\\");
            else if (c < 0x20 || c > 0x7E)  sb.append(String.format("\\u%04X", (int)c));
            else if (c == ' ' && i == 0)    sb.append("\\ ");
            else                            sb.append(c);
        }

        pw.println(sb);
    }

    private void printInput(Input input, InputScope scope, int owner, String ordinal)
    {
        if (input.getLogicNumber() == 0 || input.getConfiguration() == Configuration.IC_NOT_USED) return;

        for (InputAttribute a : InputAttribute.values()) {
            String v = a.value.apply(input);
            String d = a == InputAttribute.NAME ? String.format(scope.get(a).def, input.getLogicNumber()) : scope.get(a).def;

            if (!d.equals(v)) {
                String k = ordinal == null ? String.format(scope.get(a).key, owner) : String.format(scope.get(a).key, owner, ordinal);

                printProperty(k, v);
            }
        }

        pw.println();
    }

    private void property(String key, String def, String value)
    {
        if (!def.equals(value)) printProperty(key, value);
    }

    private void property(String key, String def, boolean value)                    { property(key, def, Boolean.toString(value)); }
    private void property(String key, String def, byte value)                       { property(key, def, Integer.toString(value & 0xFF)); }
    private void property(String key, String def, int value)                        { property(key, def, Integer.toString(value)); }
    private void property(String key, String def, Enum<?> value, int prefixLength)  { if (value != null) property(key, def, value.toString().substring(prefixLength)); }

    private void printCommand(int ordinal, final String dayClass, Command c) {
        property(String.format(Config.K_TIME_PROGRAMMER_COMMAND_ACTION, dayClass, ordinal),         Config.D_TIME_PROGRAMMER_COMMAND_ACTION,        c.getAction(), 3);
        property(String.format(Config.K_TIME_PROGRAMMER_COMMAND_OBJECT, dayClass, ordinal),         Config.D_TIME_PROGRAMMER_COMMAND_OBJECT,        c.getObject());
        property(String.format(Config.K_TIME_PROGRAMMER_COMMAND_OBJECT_TYPE, dayClass, ordinal),    Config.D_TIME_PROGRAMMER_COMMAND_OBJECT_TYPE,   c.getObjectType(), 4);
        property(String.format(Config.K_TIME_PROGRAMMER_COMMAND_HOUR, dayClass, ordinal),           Config.D_TIME_PROGRAMMER_COMMAND_HOUR,          c.getHour());
        property(String.format(Config.K_TIME_PROGRAMMER_COMMAND_MINUTE, dayClass, ordinal),         Config.D_TIME_PROGRAMMER_COMMAND_MINUTE,        c.getMinute());
    }

    /**
     * Creates the writer.
     *
     * @param param the stream to write to
     */
    public PropertiesWriter(OutputStream param)
    {
        super(param);
    }

    @Override
    public void write(Model model) throws ElkrommException, IOException
    {
        pw = new PrintWriter(os);

        pw.println("# ELKRON MP-508 EMULATOR - Configuration file");
        pw.println();

        if (model.plantCode != -1) property(Config.K_PLANT_CODE, Config.D_PLANT_CODE, String.format("%08d", model.plantCode));

        property(Config.K_TECHNICAL_CODE, Config.D_TECHNICAL_CODE, String.format("%06d", model.technicalPin));

        writePeripheralUnits(model);
        writeAreasAndPartitions(model);
        writeUsers(model);
        writeKeys(model);
        writeExpansions(model);
        writeKeypads(model);
        writeReaders(model);
        writeParametersEnablings(model);
        writeTimeProgrammer(model);
        writePhoneParameters(model);
        writePstnGsm(model);
        writePhoneNumbers(model);
        writeSMSs(model);
        writeC200bParameters(model);

        pw.flush();
        // pw.close();
    }

    private void writePeripheralUnits(Model model)
    {
        if (model.peripheralUnits == null) return;

        pw.println("# Peripheral units");
        property(Config.K_KEYPADS,     Config.D_KEYPADS,    Integer.toString(model.peripheralUnits.getKeypadNum()));
        property(Config.K_READERS,     Config.D_READERS,    Integer.toString(model.peripheralUnits.getReaderNum()));
        property(Config.K_EXPANSIONS,  Config.D_EXPANSIONS, Integer.toString(model.peripheralUnits.getExpansionNum()));
        pw.println();
    }

    private void writeAreasAndPartitions(Model model)
    {
        if (model.areasAndPartitions == null) return;

        pw.println("# Areas");
        property(Config.K_AREAS,       Config.D_AREAS,  Integer.toString(model.areasAndPartitions.getAreaNum() & 0xFF));
        pw.println();

        for (int i = 0; i < model.areasAndPartitions.getAreaNum(); i++) {
            Area a = model.areasAndPartitions.getArea(i);

            property(String.format(Config.K_AREA_NAME, i + 1),          Config.D_AREA_NAME[i],          a.getName());
            property(String.format(Config.K_AREA_PARTITIONS, i + 1),    Config.D_AREA_PARTITIONS[i],    ElkrommUtils.packPartitions(a.getAssociatedPartitions()));
            pw.println();
        }

        pw.println("# Partitions");
        property(Config.K_PARTITIONS,  Config.D_PARTITIONS, Integer.toString(model.areasAndPartitions.getPartitionNum() & 0xFF));
        pw.println();

        for (int i = 1; i <= model.areasAndPartitions.getPartitionNum(); i++) {
            Partition p = model.areasAndPartitions.getPartition(i - 1);
            
            property(String.format(Config.K_PARTITION_NAME, i),         Config.D_PARTITION_NAME,        p.getName());
            property(String.format(Config.K_PARTITION_VOCAL_NAME, i),   Config.D_PARTITION_VOCAL_NAME,  p.isVocalName());
            property(String.format(Config.K_PARTITION_TYPE, i),         Config.D_PARTITION_TYPE,        p.getType(), 0);
            property(String.format(Config.K_PARTITION_ENTRY_TIME, i),   Config.D_PARTITION_ENTRY_TIME,  p.getEntryDelay(), 3);
            property(String.format(Config.K_PARTITION_EXIT_TIME, i),    Config.D_PARTITION_EXIT_TIME,   p.getExitDelay(), 3);
            pw.println();
        }
    }

    private void writeUsers(Model model)
    {
        if (model.users == null) return;

        pw.println("# Users");

        for (int i = 0; i < model.users.length; i++) {
            User u = (User)model.users[i];

            property(String.format(Config.K_USER_NAME, i + 1),          Config.D_USER_NAME[i],          u.getName());
            property(String.format(Config.K_USER_ENABLINGS, i + 1),     Config.D_USER_ENABLINGS[i],     u.getEnabling());
            property(String.format(Config.K_USER_PARTITIONS, i + 1),    Config.D_USER_PARTITIONS[i],    ElkrommUtils.packPartitions(u.getAssociatedPartitions()));
            pw.println();
        }
    }

    private void writeKeys(Model model)
    {
        if (model.keys == null) return;

        pw.println("# Keys");

        for (int i = 1; i <= model.keys.length; i++) {
            Key k = (Key)model.keys[i - 1];

            property(String.format(Config.K_KEY_NAME, i),           Config.D_KEY_NAME,              k.getName());
            property(String.format(Config.K_KEY_ENABLINGS, i),      Config.D_KEY_ENABLINGS,         k.getEnabling());
            property(String.format(Config.K_KEY_SPECIALIZATION, i), Config.D_KEY_SPECIALIZATION,    k.getSpecialization(), 3);
            property(String.format(Config.K_KEY_PARTITIONS, i),     Config.D_KEY_PARTITIONS,        ElkrommUtils.packPartitions(k.getAssociatedPartitions()));
            pw.println();
        }
    }

    private void writeExpansions(Model model)
    {
        if (model.expansions == null) return;

        pw.println("# Expansions");

        for (Expansion e : model.expansions) {
            property(String.format(Config.K_EXPANSION_NAME, e.getAddress()),    e.getAddress() == 0 ? Config.D_EMBEDDED_EXPANSION_NAME : String.format(Config.D_EXPANSION_NAME, e.getAddress()),    e.getName());
            property(String.format(Config.K_EXPANSION_VERSION, e.getAddress()), e.getAddress() == 0 ? Config.D_EMBEDDED_EXPANSION_VERSION : Config.D_EXPANSION_VERSION,                             e.getVersion());
            pw.println();
        }

        pw.println("# Inputs");

        for (Expansion e : model.expansions) {
            e.forEachInput(input -> printInput(input, INPUT, input.getLogicNumber(), null));
        }

        pw.println("# Outputs");

        for (Expansion e : model.expansions) {
            e.forEachOutput(output -> {
                if (output.getLogicNumber() != 0 && output.getType() != Type.OT_NOT_USED) {
                    property(String.format(Config.K_OUTPUT_TYPE, output.getLogicNumber()),              Config.D_OUTPUT_TYPE,                                           output.getType(), 3);
                    property(String.format(Config.K_OUTPUT_PARTITIONS, output.getLogicNumber()),        Config.D_OUTPUT_PARTITIONS,                                     ElkrommUtils.packPartitions(output.getAssociatedPartitions()));
                    property(String.format(Config.K_OUTPUT_SPECIALIZATION, output.getLogicNumber()),    Config.D_OUTPUT_SPECIALIZATION,                                 output.getSpecialization(), 3);
                    property(String.format(Config.K_OUTPUT_NAME, output.getLogicNumber()),              String.format(Config.D_OUTPUT_NAME, output.getLogicNumber()),   output.getName());
                    pw.println();
                }
            });
        }
    }

    private void writeKeypads(Model model)
    {
        if (model.keypads != null) {
            pw.println("# Keypads");

            for (Keypad k : model.keypads) {
                property(String.format(Config.K_KEYPAD_VERSION, k.getAddress()),        Config.D_KEYPAD_VERSION,        k.getVersion());

                printInput(k.getFirstInput(), KEYPAD, k.getAddress(), Config.InputOrdinal.FIRST.toString().toLowerCase());
                printInput(k.getSecondInput(), KEYPAD, k.getAddress(), Config.InputOrdinal.SECOND.toString().toLowerCase());

                property(String.format(Config.K_KEYPAD_ENABLINGS, k.getAddress()),      Config.D_KEYPAD_ENABLINGS,      k.getEnablings());
                property(String.format(Config.K_KEYPAD_PARTITIONS, k.getAddress()),     Config.D_KEYPAD_PARTITIONS,     ElkrommUtils.packPartitions(k.getAssociatedPartitions()));
                property(String.format(Config.K_KEYPAD_AUDIO_FEATURES, k.getAddress()), Config.D_KEYPAD_AUDIO_FEATURES, k.getAudioFeatures());
                property(String.format(Config.K_KEYPAD_NAME, k.getAddress()),           Config.D_KEYPAD_NAME,           k.getName());
                pw.println();
            }
        }
    }

    private void writeReaders(Model model)
    {
        if (model.readers != null) {
            pw.println("# Readers");

            for (Reader r : model.readers) {
                printInput(r.getFirstInput(), READER, r.getAddress(), Config.InputOrdinal.FIRST.toString().toLowerCase());
                printInput(r.getSecondInput(), READER, r.getAddress(), Config.InputOrdinal.SECOND.toString().toLowerCase());

                property(String.format(Config.K_READER_LED, r.getAddress(), 1),     Config.D_READER_LED,        r.getLed1(), 2);
                property(String.format(Config.K_READER_LED, r.getAddress(), 2),     Config.D_READER_LED,        r.getLed2(), 2);
                property(String.format(Config.K_READER_LED, r.getAddress(), 3),     Config.D_READER_LED,        r.getLed3(), 2);
                property(String.format(Config.K_READER_LED, r.getAddress(), 4),     Config.D_READER_LED,        r.getLed4(), 2);
                property(String.format(Config.K_READER_ENABLINGS, r.getAddress()),  Config.D_READER_ENABLINGS,  r.getEnablings());
                property(String.format(Config.K_READER_NAME, r.getAddress()),       Config.D_READER_NAME,       r.getName());
                pw.println();
            }
        }
    }

    private void writeParametersEnablings(Model model)
    {
        if (model.parametersEnablings == null) return;

        pw.println("# Parameters & enablings");

        property(Config.K_PARAMETERS_ENABLINGS_BURGLAR_TIME,    Config.D_PARAMETERS_ENABLINGS_BURGLAR_TIME,     model.parametersEnablings.getBurglarTime(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_EMERGENCY_TIME,  Config.D_PARAMETERS_ENABLINGS_EMERGENCY_TIME,   model.parametersEnablings.getEmergencyTime(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_PRE_ALARM_TIME,  Config.D_PARAMETERS_ENABLINGS_PRE_ALARM_TIME,   model.parametersEnablings.getPreAlarmTime(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_ALARM_COUNT,     Config.D_PARAMETERS_ENABLINGS_ALARM_COUNT,      model.parametersEnablings.getAlarmCount(), 5);
        property(Config.K_PARAMETERS_ENABLINGS_POWER_LACK,      Config.D_PARAMETERS_ENABLINGS_POWER_LACK,       model.parametersEnablings.getPowerLack(), 5);
        property(Config.K_PARAMETERS_ENABLINGS_PLAY,            Config.D_PARAMETERS_ENABLINGS_PLAY,             model.parametersEnablings.getPlay());
        property(Config.K_PARAMETERS_ENABLINGS_HELP,            Config.D_PARAMETERS_ENABLINGS_HELP,             model.parametersEnablings.getHelp(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_HELP_KEYPAD,     Config.D_PARAMETERS_ENABLINGS_HELP_KEYPAD,      model.parametersEnablings.getHelpKeypad(), 5);
        property(Config.K_PARAMETERS_ENABLINGS_LAN,             Config.D_PARAMETERS_ENABLINGS_LAN,              model.parametersEnablings.getLan(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_TIME_PROGRAMMER, Config.D_PARAMETERS_ENABLINGS_TIME_PROGRAMMER,  model.parametersEnablings.getTimeProgrammer(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_NOTICE,          Config.D_PARAMETERS_ENABLINGS_NOTICE,           model.parametersEnablings.getNotice(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_DST,             Config.D_PARAMETERS_ENABLINGS_DST,              model.parametersEnablings.getDST());
        property(Config.K_PARAMETERS_ENABLINGS_DST_ON,          Config.D_PARAMETERS_ENABLINGS_DST_ON,           model.parametersEnablings.getOn(), 4);
        property(Config.K_PARAMETERS_ENABLINGS_DST_OFF,         Config.D_PARAMETERS_ENABLINGS_DST_OFF,          model.parametersEnablings.getOff(), 4);
        pw.println();
    }

    private void writeTimeProgrammer(Model model)
    {
        if (model.timeProgrammer == null) return;

        pw.println("# Time programmer");

        for (int i = 0; i < model.timeProgrammer.getWorkingDaysCommands().length; i++) {
            printCommand(i + 1, ElkrommUtils.toCamelCase(DayClass.DCCDC_WORKING_DAY.toString().substring(6)), model.timeProgrammer.getWorkingDaysCommands()[i]);
        }

        for (int i = 0; i < model.timeProgrammer.getPreHolidayDaysCommands().length; i++) {
            printCommand(i + 1, ElkrommUtils.toCamelCase(DayClass.DCCDC_PRE_HOLIDAY.toString().substring(6)), model.timeProgrammer.getPreHolidayDaysCommands()[i]);
        }

        for (int i = 0; i < model.timeProgrammer.getHolidayDaysCommands().length; i++) {
            printCommand(i + 1, ElkrommUtils.toCamelCase(DayClass.DCCDC_HOLIDAY.toString().substring(6)), model.timeProgrammer.getHolidayDaysCommands()[i]);
        }

        for (Weekday weekday : Weekday.values()) {
            property(String.format(Config.K_TIME_PROGRAMMER_DAY_CLASSES, weekday.toString().toLowerCase()), Config.D_TIME_PROGRAMMER_DAY_CLASSES[weekday.ordinal()], model.timeProgrammer.getDayClasses()[weekday.ordinal()], 6);
        }

        pw.println();
    }

    private void writePhoneParameters(Model model)
    {
        if (model.phoneParameters == null) return;

        pw.println("# Phone parameters");

        property(Config.K_PHONE_PARAMETERS_CALL_DELAY,                      Config.D_PHONE_PARAMETERS_CALL_DELAY,                       model.phoneParameters.getCallDelay(), 4);
        property(Config.K_PHONE_PARAMETERS_RETURN_CALL,                     Config.D_PHONE_PARAMETERS_RETURN_CALL,                      model.phoneParameters.getReturnCall(), 5);
        property(Config.K_PHONE_PARAMETERS_REMOTE_SURVEILLANCE,             Config.D_PHONE_PARAMETERS_REMOTE_SURVEILLANCE,              model.phoneParameters.getRemoteSurveillance(), 4);
        property(Config.K_PHONE_PARAMETERS_VOICE_MESSAGE_SENDING_MODE,      Config.D_PHONE_PARAMETERS_VOICE_MESSAGE_SENDING_MODE,       model.phoneParameters.getVoiceMessagesSendingMode(), 7);
        property(Config.K_PHONE_PARAMETERS_CYCLIC_TEST_CALL_FREQUENCY,      Config.D_PHONE_PARAMETERS_CYCLIC_TEST_CALL_FREQUENCY,       model.phoneParameters.getCyclicTestCallFrequency(), 7);
        property(Config.K_PHONE_PARAMETERS_CYCLIC_TEST_CALL_PHONE_NUMBER,   Config.D_PHONE_PARAMETERS_CYCLIC_TEST_CALL_PHONE_NUMBER,    model.phoneParameters.getCyclicTestCallPhoneNumber());
        property(Config.K_PHONE_PARAMETERS_CYCLIC_TEST_CALL_HOUR,           Config.D_PHONE_PARAMETERS_CYCLIC_TEST_CALL_HOUR,            model.phoneParameters.getCyclicTestCallHour());
        property(Config.K_PHONE_PARAMETERS_CYCLIC_TEST_CALL_MINUTE,         Config.D_PHONE_PARAMETERS_CYCLIC_TEST_CALL_MINUTE,          model.phoneParameters.getCyclicTestCallMinute());
        property(Config.K_PHONE_PARAMETERS_CYCLIC_TEST_CALL_INTERVAL,       Config.D_PHONE_PARAMETERS_CYCLIC_TEST_CALL_INTERVAL,        model.phoneParameters.getCyclicTestCallInterval(), 7);
        pw.println();
    }

    private void writePstnGsm(Model model)
    {
        if (model.pstnGsm == null) return;

        pw.println("# PSTN GSM");

        property(Config.K_PSTNGSM_ENABLE_PSTN,                  Config.D_PSTNGSM_ENABLE_PSTN,                   model.pstnGsm.getEnablePSTN(), 4);
        property(Config.K_PSTNGSM_COUNTRY,                      Config.D_PSTNGSM_COUNTRY,                       model.pstnGsm.getCountry(), 4);
        property(Config.K_PSTNGSM_PABX_LOCAL_ACCESS_DIGIT,      Config.D_PSTNGSM_PABX_LOCAL_ACCESS_DIGIT,       model.pstnGsm.getPABXLocalAccessDigit(), 7);
        property(Config.K_PSTNGSM_TONE_CONTROL,                 Config.D_PSTNGSM_TONE_CONTROL,                  model.pstnGsm.getToneControl(), 4);
        property(Config.K_PSTNGSM_ANSWER_CONTROL,               Config.D_PSTNGSM_ANSWER_CONTROL,                model.pstnGsm.getAnswerControl(), 4);
        property(Config.K_PSTNGSM_PSTN_LINE_TEST_FREQUENCY,     Config.D_PSTNGSM_PSTN_LINE_TEST_FREQUENCY,      model.pstnGsm.getPSTNLineTestFrequency(), 7);
        property(Config.K_PSTNGSM_PSTN_ANSWERING_MACHINE_RINGS, Config.D_PSTNGSM_PSTN_ANSWERING_MACHINE_RINGS,  model.pstnGsm.getPSTNAnsweringMachineRings(), 7);
        property(Config.K_PSTNGSM_ENABLE_GSM,                   Config.D_PSTNGSM_ENABLE_GSM,                    model.pstnGsm.getEnableGSM(), 4);
        property(Config.K_PSTNGSM_ENABLE_GSM_ANSWERING_MACHINE, Config.D_PSTNGSM_ENABLE_GSM_ANSWERING_MACHINE,  model.pstnGsm.getEnableGSMAnsweringMachine(), 4);
        property(Config.K_PSTNGSM_ENABLE_INCOMING_SMS,          Config.D_PSTNGSM_ENABLE_INCOMING_SMS,           model.pstnGsm.getEnableIncomingSMS(), 4);
        property(Config.K_PSTNGSM_GSM_PIN,                      Config.D_PSTNGSM_GSM_PIN,                       model.pstnGsm.getGSMPin());
        property(Config.K_PSTNGSM_EXPIRATION_MONTH,             Config.D_PSTNGSM_EXPIRATION_MONTH,              model.pstnGsm.getExpirationMonth());
        property(Config.K_PSTNGSM_EXPIRATION_YEAR,              Config.D_PSTNGSM_EXPIRATION_YEAR,               model.pstnGsm.getExpirationYear());
        pw.println();
    }

    private void writePhoneNumbers(Model model)
    {
        if (model.phoneNumbersSendingCodes == null) return;

        pw.println("# Phone numbers");

        for (int i = 1; i <= model.phoneNumbersSendingCodes.getPhoneNumbers().length; i++) {
            PhoneNumber phoneNumber = model.phoneNumbersSendingCodes.getPhoneNumbers()[i - 1];

            property(String.format(Config.K_PHONE_NUMBERS_PHONE_NUMBER, i),     Config.D_PHONE_NUMBERS_PHONE_NUMBER,    phoneNumber.getPhoneNumber());
            property(String.format(Config.K_PHONE_NUMBERS_PARTITIONS, i),       Config.D_PHONE_NUMBERS_PARTITIONS,      ElkrommUtils.packPartitions(phoneNumber.getAssociatedPartitions()));
            property(String.format(Config.K_PHONE_NUMBERS_TYPE, i),             Config.D_PHONE_NUMBERS_TYPE,            phoneNumber.getType(), 4);
            property(String.format(Config.K_PHONE_NUMBERS_SENDING_MODE, i),     Config.D_PHONE_NUMBERS_SENDING_MODE,    phoneNumber.getSendingMode(), 5);

            Iterator<PhoneNumber.Event> it = phoneNumber.getAssignedEventsIterator();
            StringBuilder                sb = new StringBuilder();

            while (it.hasNext()) {
                sb.append(it.next().toString().substring(6));

                if (it.hasNext()) sb.append(",");
            }

            property(String.format(Config.K_PHONE_NUMBERS_ASSIGNED_EVENTS, i),  Config.D_PHONE_NUMBERS_ASSIGNED_EVENTS, sb.toString());
            pw.println();
        }
    }

    private void writeSMSs(Model model)
    {
        if (model.sMSs == null) return;

        pw.println("# SMSs");

        for (int i = 0; i < model.sMSs.getSMSs().length; i++) {
            property(String.format(Config.K_SMSES_TEXT, i + 1),     Config.D_SMSES_TEXT[i],    model.sMSs.getSMSs()[i].getText());
        }

        pw.println();
    }

    private void writeC200bParameters(Model model)
    {
        if (model.c200bParameters == null) return;

        pw.println("# C200b Parameters");

        property(Config.K_C200B_RESERVED,                                                                                               Config.D_C200B_RESERVED,    ElkrommUtils.bytesToHex(model.c200bParameters.getReserved()));

        // stable output: the maps in the DTOs are HashMaps
        Map<C200bParameters.Event,Byte>   ec = new TreeMap<>(model.c200bParameters.getEventCodes());

        for (C200bParameters.Event event : ec.keySet()) {
            property(String.format(Config.K_C200B_EVENT_CODES, ElkrommUtils.toCamelCase(event.toString().substring(5))),    Config.D_C200B_EVENT_CODES,  ec.get(event));
        }

        property(Config.K_C200B_INPUT_CODES,                                                                                            Config.D_C200B_INPUT_CODES, ElkrommUtils.bytesToHex(model.c200bParameters.getInputCodes()));
    }
}
