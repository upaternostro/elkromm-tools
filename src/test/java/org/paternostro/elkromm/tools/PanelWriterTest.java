package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.junit.Rule;
import org.junit.Test;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.dto.Checksums;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.tools.model.Model;
import org.paternostro.elkromm.tools.model.actions.PanelReader;
import org.paternostro.elkromm.tools.model.actions.PanelWriter;

/**
 * Tests of {@link PanelWriter}, against an emulator.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 * 
 * @author Anthrop\c Claude Sonnet 5.5
 */
public class PanelWriterTest
{
    @Rule
    public EmulatorSupport.ConfigRule   configRule = new EmulatorSupport.ConfigRule();

    /** Facade that remembers the names of the methods called on it. */
    private static ElkrommFacade recordingFacade(ElkrommFacade facade, List<String> calls)
    {
        return (ElkrommFacade)Proxy.newProxyInstance(ElkrommFacade.class.getClassLoader(), new Class<?>[] {ElkrommFacade.class}, (proxy, method, args) -> {
            calls.add(method.getName());

            try {
                return method.invoke(facade, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private void setNamedUser() throws Exception
    {
        Properties  properties = new Properties();

        properties.setProperty(String.format(Config.K_USER_NAME, 3), "Alice");
        configRule.setProperties(properties);
    }

    @Test
    public void testWritesEveryBlockOfACompleteModel() throws Exception
    {
        List<String>    calls = new ArrayList<>();

        try (ElkrommFacade facade = EmulatorSupport.openFacade()) {
            Model   model = new PanelReader(facade).read();

            new PanelWriter(recordingFacade(facade, calls)).write(model);
        }

        for (String name : new String[] {"setAreasAndPartitions", "setUsers", "setKeys", "setExpansions", "setPhoneNumbersSendingCodes", "setPhoneParameters", "setPSTNGSM", "setSMSs", "setC200bParameters", "setTimeProgrammer", "setParametersEnablings"}) {
            assertTrue(name + " should have been called, calls: " + calls, calls.contains(name));
        }
    }

    @Test
    public void testCredentialsAreLeftAloneWhenTheModelHasNone() throws Exception
    {
        List<String>    calls = new ArrayList<>();

        try (ElkrommFacade facade = EmulatorSupport.openFacade()) {
            Model   model = new PanelReader(facade).read();

            model.users = null;
            model.keys = null;

            new PanelWriter(recordingFacade(facade, calls)).write(model);
        }

        assertFalse("setUsers must not be called, calls: " + calls, calls.contains("setUsers"));
        assertFalse("setKeys must not be called, calls: " + calls, calls.contains("setKeys"));
        assertTrue(calls.contains("setAreasAndPartitions"));
        assertTrue(calls.contains("setParametersEnablings"));
    }

    @Test
    public void testUsersOfThePanelSurviveAModelWithoutCredentials() throws Exception
    {
        setNamedUser();

        try (ElkrommFacade facade = EmulatorSupport.openFacade()) {
            Model       model = new PanelReader(facade).read();
            Checksums   before = facade.getChecksums();

            model.users = null;
            model.keys = null;

            new PanelWriter(facade).write(model);

            Checksums   after = facade.getChecksums();

            assertEquals(before.getUsers(), after.getUsers());
            assertEquals(before.getKeys(), after.getKeys());
        }
    }

    @Test
    public void testModelWithoutPeripheralUnitsIsNotChecked() throws Exception
    {
        List<String>    calls = new ArrayList<>();

        try (ElkrommFacade facade = EmulatorSupport.openFacade()) {
            Model   model = new PanelReader(facade).read();

            model.peripheralUnits = null;

            new PanelWriter(recordingFacade(facade, calls)).write(model);
        }

        assertTrue(calls.contains("setAreasAndPartitions"));
    }

    @Test
    public void testOnlyTheBlocksOfTheModelAreWritten() throws Exception
    {
        List<String>    calls = new ArrayList<>();

        try (ElkrommFacade facade = EmulatorSupport.openFacade()) {
            Model   model = new PanelReader(facade).read();
            Model   partial = new Model();

            partial.peripheralUnits = model.peripheralUnits;
            partial.areasAndPartitions = model.areasAndPartitions;

            new PanelWriter(recordingFacade(facade, calls)).write(partial);
        }

        List<String>    setters = new ArrayList<>();

        for (String name : calls) {
            if (name.startsWith("set") && !name.equals("setDelay")) {
                setters.add(name);
            }
        }

        assertEquals("Only the areas and partitions should have been written", java.util.Collections.singletonList("setAreasAndPartitions"), setters);
    }
}
