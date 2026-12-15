package org.paternostro.elkromm.tools;

import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.TreeSet;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.ExpectedException;
import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.tools.model.Model;
import org.paternostro.elkromm.tools.model.actions.PropertiesWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PropertiesWriterTest
{
    public static final Logger logger = LoggerFactory.getLogger(PropertiesWriterTest.class);

    public static final int PLANT_CODE  = 12345678;
    public static final int TECH_PIN    = 987654;

    @Rule
    public EmulatorSupport.ConfigRule   configRule = new EmulatorSupport.ConfigRule();

    private Properties getEmulatorProperties(Properties properties, int plantCode, int clientPlantCode, int clientPIN) throws Exception
    {
        configRule.setProperties(properties);

        Model   model = EmulatorSupport.readModel(plantCode, clientPlantCode, clientPIN);

        try (ByteArrayOutputStream  output = new ByteArrayOutputStream()) {
            PropertiesWriter    writer = new PropertiesWriter(output);

            writer.write(model);

            try (ByteArrayInputStream input = new ByteArrayInputStream(output.toByteArray())) {
                Properties  p = new Properties();

                p.load(input);

                return p;
            }
        }
    }

    private void assertPropertiesEqual(Properties expected, Properties actual)
    {
        TreeSet<String> keys = new TreeSet<>(expected.stringPropertyNames());
        List<String>    diffs = new ArrayList<>();

        keys.addAll(actual.stringPropertyNames());

        for (String key : keys) {
            String  e = expected.getProperty(key);
            String  a = actual.getProperty(key);

            if (e == null)          diffs.add("unexpected " + key + "=" + a);
            else if (a == null)     diffs.add("missing    " + key + "=" + e);
            else if (!e.equals(a))  diffs.add("different  " + key + ": expected " + e + ", found " + a);
        }

        if (!diffs.isEmpty()) {
            fail(diffs.size() + " difference(s):\n" + String.join("\n", diffs.subList(0, Math.min(20, diffs.size()))));
        }
    }

    @Test
    public void testPropertiesWriterMostDefaults() throws Exception
    {
        Properties  properties = new Properties();

        properties.setProperty(Config.K_PLANT_CODE, Integer.toString(PLANT_CODE));
        properties.setProperty(Config.K_TECHNICAL_CODE, Integer.toString(TECH_PIN));

        assertPropertiesEqual(properties, getEmulatorProperties(properties, PLANT_CODE, PLANT_CODE, TECH_PIN));
    }

    @Test
    public void testPropertiesWriterAllDefaults() throws Exception
    {
        Properties  properties = new Properties();

        assertPropertiesEqual(properties, getEmulatorProperties(properties, Integer.parseInt(Config.D_PLANT_CODE), Integer.parseInt(Config.D_PLANT_CODE), Integer.parseInt(Config.D_TECHNICAL_CODE)));
    }

    @Rule
    public ExpectedException exceptionRule = ExpectedException.none();

    @Test
    public void testWrongLogin() throws Exception
    {
        exceptionRule.expect(ElkrommException.class);
        exceptionRule.expectMessage("No ACK received");

        Properties  properties = new Properties();

        properties.setProperty(Config.K_PLANT_CODE, Integer.toString(PLANT_CODE));
        properties.setProperty(Config.K_TECHNICAL_CODE, Integer.toString(TECH_PIN));

        getEmulatorProperties(properties, PLANT_CODE, 98765432, 123456);
    }

    @Test
    public void testLeadingZeros() throws Exception
    {
        Properties  properties = new Properties();

        properties.setProperty(Config.K_PLANT_CODE, "00001234");
        properties.setProperty(Config.K_TECHNICAL_CODE, "000123");

        assertPropertiesEqual(properties, getEmulatorProperties(properties, 1234, 1234, 123));
    }
}
