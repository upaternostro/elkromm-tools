package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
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

    private static InjectableConfig  config;

    private static InjectableConfig allocateConfig()
    {
        Config  config = Config.getInstance();

        if (!(config instanceof InjectableConfig)) throw new IllegalStateException("Config is not injectable (class: " + config.getClass().getName() + "), check " + Config.PROPERTIES_FILE_NAME);

        return (InjectableConfig)config;      
    }

    @BeforeClass
    public static void initClass()
    {
        Properties  properties = new Properties();

        properties.setProperty(Config.K_PLANT_CODE, Integer.toString(PLANT_CODE));
        properties.setProperty(Config.K_TECHNICAL_CODE, Integer.toString(TECH_PIN));

        config = allocateConfig();
        config.setProperties(properties);
    }

    private Endpoint startServer() throws IOException
    {
        Channel c2s = new Channel();
        Channel s2c = new Channel();
        
        ClientConnection server = new ClientConnection(EndpointFactory.getFactory().getPipeEndpoint(s2c, c2s), new org.paternostro.elkromm.emulator.Model());
        server.start();

        return EndpointFactory.getFactory().getPipeEndpoint(c2s, s2c);
    }

    @Before
    public void initTest()
    {
        config.snapshot();
    }

    @Test
    public void testPropertiesWriterDefaults() throws IOException
    {
        try (ElkrommFacade facade = ElkrommFactory.getFactory().getElkrommFacade(startServer(), PLANT_CODE)) {
            facade.setDelay(0);
            facade.connect();
            facade.login(PLANT_CODE, TECH_PIN);

            PanelReader         reader = new PanelReader(facade);
            Model               model = reader.read();

            model.plantCode = PLANT_CODE;
            model.technicalPin = TECH_PIN;

            try (ByteArrayOutputStream  output = new ByteArrayOutputStream()) {
                PropertiesWriter    writer = new PropertiesWriter(output);

                writer.write(model);

                Properties          p = new Properties();

                try (ByteArrayInputStream input = new ByteArrayInputStream(output.toByteArray())) {
                    p.load(input);

                    assertEquals(2, p.size());
                    assertEquals(new HashSet<>(Arrays.asList(Config.K_PLANT_CODE, Config.K_TECHNICAL_CODE)), p.stringPropertyNames());
                    assertEquals(Integer.toString(PLANT_CODE), p.getProperty(Config.K_PLANT_CODE));
                    assertEquals(Integer.toString(TECH_PIN), p.getProperty(Config.K_TECHNICAL_CODE));
                }
            }
        } catch (ElkrommException e) {
            logger.error("Error accessing facade", e);
            fail();
        } catch (IOException e) {
            logger.error("IO error", e);
            fail();
        }
    }

    @After 
    public void deInitTest()
    {
        config.restore();
    }
}
