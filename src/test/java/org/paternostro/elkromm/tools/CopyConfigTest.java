package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.paternostro.elkromm.tools.model.Model;

/**
 * Tests of the parts of {@link CopyConfig} that do not need a command line.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 *
 * @author Anthrop\c Claude Sonnet 5.5
 */
public class CopyConfigTest
{
    @Test
    public void testLevelWithoutCredentialsDropsUsersAndKeys() throws Exception
    {
        Model   model = EmulatorSupport.readModel();

        assertNotNull(model.users);
        assertNotNull(model.keys);

        CopyConfig.applyLevel(model, CopyConfig.Level.NO_CREDENTIALS);

        assertNull(model.users);
        assertNull(model.keys);
        // the rest is untouched
        assertNotNull(model.areasAndPartitions);
        assertNotNull(model.parametersEnablings);
    }

    @Test
    public void testLevelWithCredentialsKeepsEverything() throws Exception
    {
        Model   model = EmulatorSupport.readModel();

        CopyConfig.applyLevel(model, CopyConfig.Level.CREDENTIALS);

        assertNotNull(model.users);
        assertNotNull(model.keys);
    }
}
