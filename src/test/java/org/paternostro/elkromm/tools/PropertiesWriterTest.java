package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.emulator.ClientConnection;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.emulator.InjectableConfig;
import org.paternostro.elkromm.tools.model.Model;
import org.paternostro.elkromm.tools.model.actions.PanelReader;
import org.paternostro.elkromm.tools.model.actions.PropertiesWriter;
import org.paternostro.mock.ipc.Channel;
import org.paternostro.mock.ipc.Endpoint;
import org.paternostro.mock.ipc.EndpointFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PropertiesWriterTest
{
    public static final Logger logger = LoggerFactory.getLogger(PropertiesWriterTest.class);

    public static final int PLANT_CODE = 12345678;
    public static final int TECH_PIN = 987654;

    private InjectableConfig  config;

    @Before
    public void initTest()
    {
        Config  tempConfig = Config.getInstance();

        if (!(tempConfig instanceof InjectableConfig)) throw new IllegalStateException("Config is not injectable (class: " + tempConfig.getClass().getName() + "), check " + Config.PROPERTIES_FILE_NAME);

        config = (InjectableConfig)tempConfig;
        config.snapshot();
    }

    private Endpoint startServer() throws IOException
    {
        Channel c2s = new Channel();
        Channel s2c = new Channel();
        
        ClientConnection server = new ClientConnection(EndpointFactory.getFactory().getPipeEndpoint(s2c, c2s), new org.paternostro.elkromm.emulator.Model());
        server.start();

        return EndpointFactory.getFactory().getPipeEndpoint(c2s, s2c);
    }

    private Properties getEmulatorProperties(Properties properties, int plantCode, int clientPlantCode, int clientPIN) throws Exception
    {
        config.setProperties(properties);

        try (ElkrommFacade facade = ElkrommFactory.getFactory().getElkrommFacade(startServer(), plantCode)) {
            facade.setDelay(0);
            facade.connect();
            facade.login(clientPlantCode, clientPIN);

            PanelReader reader = new PanelReader(facade);
            Model       model = reader.read();

            model.plantCode = clientPlantCode;
            model.technicalPin = clientPIN;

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
    }

    @Test
    public void testPropertiesWriterMostDefaults() throws Exception
    {
        Properties  properties = new Properties();

        properties.setProperty(Config.K_PLANT_CODE, Integer.toString(PLANT_CODE));
        properties.setProperty(Config.K_TECHNICAL_CODE, Integer.toString(TECH_PIN));

        Properties  p = getEmulatorProperties(properties, PLANT_CODE, PLANT_CODE, TECH_PIN);

        assertNotNull(p);
        assertEquals(2, p.size());
        assertEquals(new HashSet<>(Arrays.asList(Config.K_PLANT_CODE, Config.K_TECHNICAL_CODE)), p.stringPropertyNames());
        assertEquals(Integer.toString(PLANT_CODE), p.getProperty(Config.K_PLANT_CODE));
        assertEquals(Integer.toString(TECH_PIN), p.getProperty(Config.K_TECHNICAL_CODE));
    }

    @Test
    public void testPropertiesWriterAllDefaults() throws Exception
    {
        Properties  properties = new Properties();
        Properties  p = getEmulatorProperties(properties, Integer.parseInt(Config.D_PLANT_CODE), Integer.parseInt(Config.D_PLANT_CODE), Integer.parseInt(Config.D_TECHNICAL_CODE));

        assertNotNull(p);
        assertEquals(0, p.size());
        assertTrue(p.isEmpty());
    }

    @Test(expected = ElkrommException.class) // org.paternostro.elkromm.ElkrommException: No ACK received
    public void testWrongLogin() throws Exception
    {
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

        Properties  p = getEmulatorProperties(properties, 1234, 1234, 123);

        assertNotNull(p);
        assertEquals(2, p.size());
        assertEquals(new HashSet<>(Arrays.asList(Config.K_PLANT_CODE, Config.K_TECHNICAL_CODE)), p.stringPropertyNames());
        assertEquals("00001234", p.getProperty(Config.K_PLANT_CODE));
        assertEquals("000123", p.getProperty(Config.K_TECHNICAL_CODE));
    }

    @After 
    public void deInitTest()
    {
        config.restore();
    }
}
