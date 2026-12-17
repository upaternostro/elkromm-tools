package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.paternostro.elkromm.tools.model.actions.ExportWriter;

/**
 * Tests that run {@link CopyConfig} as a command, in a process of its own, as a user does:
 * {@code main()} cannot be called in a test because it exits.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 *
 * @author Anthrop\c Claude Sonnet 5.5
 */
public class CopyConfigCliTest
{
    @Rule
    public TemporaryFolder  folder = new TemporaryFolder();

    private File            export;

    @Before
    public void createExport() throws Exception
    {
        export = folder.newFile("source.cfg");

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            new ExportWriter(output).write(EmulatorSupport.readModel());
            Files.write(export.toPath(), output.toByteArray());
        }
    }

    private static class Result
    {
        int     exitStatus;
        String  output;
    }

    private Result run(String... arguments) throws Exception
    {
        List<String>    command = new ArrayList<>(Arrays.asList(
                new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
                "-cp", System.getProperty("java.class.path"),
                CopyConfig.class.getName()));

        command.addAll(Arrays.asList(arguments));

        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        Result  result = new Result();

        try (InputStream is = process.getInputStream(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[]  buffer = new byte[4096];
            int     count;

            while ((count = is.read(buffer)) >= 0) {
                bos.write(buffer, 0, count);
            }

            result.output = new String(bos.toByteArray());
        }

        assertTrue("The command did not end in time", process.waitFor(60, TimeUnit.SECONDS));
        result.exitStatus = process.exitValue();

        return result;
    }

    @Test
    public void testLevelWithoutCredentials() throws Exception
    {
        Result  result = run("-f", export.getPath(), "-c", "55555555", "-L", "0", "-J", "-");

        assertEquals(result.output, 0, result.exitStatus);
        assertTrue(result.output, result.output.contains("\"users\" : null"));
        assertTrue(result.output, result.output.contains("\"keys\" : null"));
    }

    @Test
    public void testLevelWithCredentialsIsTheDefault() throws Exception
    {
        Result  explicit = run("-f", export.getPath(), "-c", "55555555", "-L", "1", "-J", "-");
        Result  implicit = run("-f", export.getPath(), "-c", "55555555", "-J", "-");

        assertEquals(explicit.output, 0, explicit.exitStatus);
        assertEquals(implicit.output, 0, implicit.exitStatus);
        assertFalse(explicit.output, explicit.output.contains("\"users\" : null"));
        assertEquals(implicit.output, explicit.output);
    }

    @Test
    public void testWrongLevels() throws Exception
    {
        for (String level : new String[] {"2", "-1", "abc"}) {
            Result  result = run("-f", export.getPath(), "-c", "55555555", "-L", level, "-J", "-");

            assertEquals("Level " + level + ": " + result.output, 1, result.exitStatus);
            // a handled error, not an exception that ends the program
            assertFalse("Level " + level + ": " + result.output, result.output.contains("Exception in thread"));
        }
    }
}
