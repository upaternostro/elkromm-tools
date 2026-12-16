package org.paternostro.elkromm.tools;

import java.io.IOException;
import java.util.Properties;

import org.junit.rules.ExternalResource;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.emulator.ClientConnection;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.emulator.InjectableConfig;
import org.paternostro.elkromm.tools.model.Model;
import org.paternostro.elkromm.tools.model.actions.PanelReader;
import org.paternostro.mock.ipc.Channel;
import org.paternostro.mock.ipc.Endpoint;
import org.paternostro.mock.ipc.EndpointFactory;

/**
 * Support for the tests that need a panel: an emulator, reached through a pipe, whose
 * configuration can be set by the test, and the {@link Model} read from it.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 * 
 * @author Anthrop\c Claude Sonnet 5.5
 */
final class EmulatorSupport
{
    private EmulatorSupport()
    {
    }

    /**
     * Rule that gives a test control over the configuration of the emulator: the configuration is
     * saved before the test and restored after it, so a test does not leak its settings to the
     * others. It must be used for every test that calls {@link #setProperties(Properties)}.
     */
    public static class ConfigRule extends ExternalResource
    {
        private InjectableConfig    config;

        @Override
        protected void before()
        {
            Config  current = Config.getInstance();

            if (!(current instanceof InjectableConfig)) {
                throw new IllegalStateException("Config is not injectable (class: " + current.getClass().getName() + "), check " + Config.PROPERTIES_FILE_NAME);
            }

            config = (InjectableConfig)current;
            config.snapshot();
        }

        @Override
        protected void after()
        {
            config.restore();
        }

        /**
         * Replaces the configuration of the emulator. It must be called before the emulator is started.
         *
         * @param properties the new configuration
         */
        public void setProperties(Properties properties)
        {
            config.setProperties(properties);
        }
    }

    /**
     * Starts an emulator that answers on a pipe, in its own thread.
     *
     * @return the client end of the pipe
     * @throws IOException if the pipe cannot be created
     */
    static Endpoint startServer() throws IOException
    {
        Channel             c2s = new Channel();
        Channel             s2c = new Channel();
        ClientConnection    server = new ClientConnection(EndpointFactory.getFactory().getPipeEndpoint(s2c, c2s), new org.paternostro.elkromm.emulator.Model());

        server.start();

        return EndpointFactory.getFactory().getPipeEndpoint(c2s, s2c);
    }

    /**
     * Starts an emulator with the current configuration and returns a facade connected to it and
     * logged in. The caller must close it.
     *
     * @param packetPlantCode the plant code the packets carry
     * @param loginPlantCode the plant code to log in with
     * @param pin the technician user PIN to log in with
     * @return the facade
     * @throws Exception if the connection or the login fail
     */
    static ElkrommFacade openFacade(int packetPlantCode, int loginPlantCode, int pin) throws Exception
    {
        ElkrommFacade   facade = ElkrommFactory.getFactory().getElkrommFacade(startServer(), packetPlantCode);

        try {
            facade.setDelay(0);
            facade.connect();
            facade.login(loginPlantCode, pin);
        } catch (Exception e) {
            facade.close();

            throw e;
        }

        return facade;
    }

    /**
     * Like {@link #openFacade(int, int, int)}, logging in with the default plant code and PIN.
     *
     * @return the facade
     * @throws Exception if the connection or the login fail
     */
    static ElkrommFacade openFacade() throws Exception
    {
        int plantCode = Integer.parseInt(Config.D_PLANT_CODE);

        return openFacade(plantCode, plantCode, Integer.parseInt(Config.D_TECHNICAL_CODE));
    }

    /**
     * Starts an emulator with the current configuration and reads the model from it. The plant code
     * and the PIN of the model are the ones used to log in.
     *
     * @param packetPlantCode the plant code the packets carry
     * @param loginPlantCode the plant code to log in with
     * @param pin the technician user PIN to log in with
     * @return the model
     * @throws Exception if the login or the reading fail
     */
    static Model readModel(int packetPlantCode, int loginPlantCode, int pin) throws Exception
    {
        try (ElkrommFacade facade = openFacade(packetPlantCode, loginPlantCode, pin)) {
            Model   model = new PanelReader(facade).read();

            model.plantCode = loginPlantCode;
            model.technicalPin = pin;

            return model;
        }
    }

    /**
     * Reads the model from an emulator with the current configuration, logging in with the
     * default plant code and PIN.
     *
     * @return the model
     * @throws Exception if the login or the reading fail
     */
    static Model readModel() throws Exception
    {
        int plantCode = Integer.parseInt(Config.D_PLANT_CODE);

        return readModel(plantCode, plantCode, Integer.parseInt(Config.D_TECHNICAL_CODE));
    }
}
