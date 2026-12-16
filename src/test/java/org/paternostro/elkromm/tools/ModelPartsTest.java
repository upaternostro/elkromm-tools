package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Properties;

import org.junit.Rule;
import org.junit.Test;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.tools.model.Model;
import org.paternostro.elkromm.tools.model.actions.ExportReader;
import org.paternostro.elkromm.tools.model.actions.ExportWriter;
import org.paternostro.elkromm.tools.model.actions.JSONWriter;
import org.paternostro.elkromm.tools.model.actions.ModelWriter;
import org.paternostro.elkromm.tools.model.actions.PropertiesWriter;
import org.paternostro.elkromm.tools.model.actions.ToStringWriter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Tests of the writers with models that lack some parts: a model without credentials (no users
 * and no keys), and a model with no part at all.
 */
public class ModelPartsTest
{
    private static final String USER_NAME = "Alice";
    private static final String KEY_NAME = "Badge";

    @Rule
    public EmulatorSupport.ConfigRule   configRule = new EmulatorSupport.ConfigRule();

    private interface WriterFactory
    {
        ModelWriter create(ByteArrayOutputStream os);
    }

    /** Model read from an emulator that has a named user and a named key. */
    private Model readModelWithCredentials() throws Exception
    {
        Properties  properties = new Properties();

        properties.setProperty(String.format(Config.K_USER_NAME, 3), USER_NAME);
        properties.setProperty(String.format(Config.K_KEY_NAME, 1), KEY_NAME);
        configRule.setProperties(properties);

        Model       model = EmulatorSupport.readModel();

        assertNotNull(model.users);
        assertNotNull(model.keys);

        return model;
    }

    private static Model withoutCredentials(Model model)
    {
        model.users = null;
        model.keys = null;

        return model;
    }

    private static Model withoutAnyPart(Model model)
    {
        model.peripheralUnits = null;
        model.expansions = null;
        model.keypads = null;
        model.readers = null;
        model.timeProgrammer = null;
        model.areasAndPartitions = null;
        model.phoneParameters = null;
        model.phoneNumbersSendingCodes = null;
        model.c200bParameters = null;
        model.sMSs = null;
        model.pstnGsm = null;
        model.users = null;
        model.keys = null;
        model.parametersEnablings = null;

        return model;
    }

    private static byte[] write(Model model, WriterFactory factory) throws Exception
    {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            factory.create(output).write(model);

            return output.toByteArray();
        }
    }

    private static byte[] export(Model model) throws Exception
    {
        return write(model, ExportWriter::new);
    }

    private static Properties properties(Model model) throws Exception
    {
        Properties  p = new Properties();

        p.load(new ByteArrayInputStream(write(model, PropertiesWriter::new)));

        return p;
    }

    @Test
    public void testExportWithoutCredentials() throws Exception
    {
        Model   full = readModelWithCredentials();
        byte[]  fullExport = export(full);
        byte[]  noCredentials = export(withoutCredentials(full));

        assertTrue("The export without credentials should be shorter", noCredentials.length < fullExport.length);

        Model   read = new ExportReader(new ByteArrayInputStream(noCredentials)).read();

        assertNull(read.users);
        assertNull(read.keys);
        assertNotNull(read.areasAndPartitions);
        assertNotNull(read.parametersEnablings);

        // what is read back is written back the same
        assertArrayEquals(noCredentials, export(read));
    }

    @Test
    public void testExportOfEmptyModelIsJustTheSignature() throws Exception
    {
        Model   model = withoutAnyPart(readModelWithCredentials());
        byte[]  bytes = export(model);

        assertEquals(CopyConfig.MAGIC.length(), bytes.length);
        assertNull(new ExportReader(new ByteArrayInputStream(bytes)).read().users);
    }

    @Test
    public void testPropertiesWithoutCredentials() throws Exception
    {
        Model       full = readModelWithCredentials();
        Properties  withCredentials = properties(full);
        Properties  noCredentials = properties(withoutCredentials(full));

        assertEquals(USER_NAME, withCredentials.getProperty(String.format(Config.K_USER_NAME, 3)));
        assertEquals(KEY_NAME, withCredentials.getProperty(String.format(Config.K_KEY_NAME, 1)));

        // the only differences are the properties of the user and of the key
        withCredentials.remove(String.format(Config.K_USER_NAME, 3));
        withCredentials.remove(String.format(Config.K_KEY_NAME, 1));

        assertEquals(withCredentials, noCredentials);
    }

    @Test
    public void testPropertiesOfEmptyModel() throws Exception
    {
        Properties  p = properties(withoutAnyPart(readModelWithCredentials()));

        assertTrue("Unexpected properties: " + p, p.isEmpty());
    }

    @Test
    public void testToStringWithoutCredentials() throws Exception
    {
        Model   model = readModelWithCredentials();
        String  full = new String(write(model, ToStringWriter::new));
        String  noCredentials = new String(write(withoutCredentials(model), ToStringWriter::new));

        assertTrue(full.contains("*** USERS ***") && full.contains("*** KEYS ***"));
        assertFalse(noCredentials.contains("*** USERS ***"));
        assertFalse(noCredentials.contains("*** KEYS ***"));
        assertTrue(noCredentials.contains("*** AREAS AND PARTITIONS ***"));
    }

    @Test
    public void testToStringOfEmptyModel() throws Exception
    {
        String  text = new String(write(withoutAnyPart(readModelWithCredentials()), ToStringWriter::new));

        assertFalse(text.contains("***") && text.contains("USERS"));
    }

    @Test
    public void testJsonWithoutCredentials() throws Exception
    {
        Model       model = withoutCredentials(readModelWithCredentials());
        JsonNode    tree = new ObjectMapper().readTree(write(model, JSONWriter::new));

        assertTrue("users should be null", tree.findValue("users").isNull());
        assertTrue("keys should be null", tree.findValue("keys").isNull());
        assertFalse(tree.findValue("areasAndPartitions").isNull());
        assertNull("The technician PIN must never be in the JSON", tree.findValue("technicalPin"));
    }

    @Test
    public void testJsonOfEmptyModel() throws Exception
    {
        JsonNode    tree = new ObjectMapper().readTree(write(withoutAnyPart(readModelWithCredentials()), JSONWriter::new));

        assertNotNull(tree);
    }
}
