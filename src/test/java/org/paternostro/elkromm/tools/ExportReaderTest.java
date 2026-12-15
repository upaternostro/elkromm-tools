package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;

import org.junit.Test;
import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.tools.model.Model;
import org.paternostro.elkromm.tools.model.actions.ExportReader;
import org.paternostro.elkromm.tools.model.actions.ExportWriter;

/**
 * Tests of {@link ExportReader}.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 * 
 * @author Anthrop\c Claude Sonnet 5.5
 */
public class ExportReaderTest
{
    /**
     * A stream that behaves like a slow pipe: it returns one byte at a time, and
     * {@link #available()} says there is nothing to read even when there is.
     */
    private static class TrickleInputStream extends InputStream
    {
        private final byte[]    data;
        private int             position = 0;

        TrickleInputStream(byte[] data)
        {
            this.data = data;
        }

        @Override
        public int read()
        {
            return position < data.length ? data[position++] & 0xFF : -1;
        }

        @Override
        public int read(byte[] buffer, int offset, int length)
        {
            if (length == 0) return 0;
            if (position >= data.length) return -1;

            buffer[offset] = data[position++];

            return 1;
        }

        @Override
        public int available()
        {
            return 0;
        }
    }

    private static byte[] export(Model model) throws Exception
    {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            new ExportWriter(output).write(model);

            return output.toByteArray();
        }
    }

    private static Model read(InputStream input) throws Exception
    {
        return new ExportReader(input).read();
    }

    @Test
    public void testReadFromSlowStream() throws Exception
    {
        byte[]  original = export(EmulatorSupport.readModel());
        Model   model = read(new TrickleInputStream(original));

        assertNotNull(model);
        // the file read byte by byte must give back the very same file
        assertArrayEquals(original, export(model));
    }

    @Test
    public void testReadFromMemoryAndFromSlowStreamAgree() throws Exception
    {
        byte[]  original = export(EmulatorSupport.readModel());

        assertArrayEquals(export(read(new ByteArrayInputStream(original))), export(read(new TrickleInputStream(original))));
    }

    @Test
    public void testTruncatedPacket() throws Exception
    {
        byte[]  original = export(EmulatorSupport.readModel());

        try {
            read(new ByteArrayInputStream(Arrays.copyOf(original, original.length - 5)));
            fail("A file ending in the middle of a packet should have been rejected");
        } catch (ElkrommException e) {
            assertTrue("Unexpected message: " + e.getMessage(), e.getMessage().contains("middle of a packet"));
        }
    }

    @Test
    public void testTruncatedSignature() throws Exception
    {
        byte[]  original = export(EmulatorSupport.readModel());

        try {
            read(new TrickleInputStream(Arrays.copyOf(original, 4)));
            fail("A file too short to hold the signature should have been rejected");
        } catch (ElkrommException e) {
            assertTrue("Unexpected message: " + e.getMessage(), e.getMessage().contains("signature"));
        }
    }

    @Test
    public void testPlantCodeIsFirstFourDigits() throws Exception
    {
        Model   model = EmulatorSupport.readModel();

        model.plantCode = 12345678;
        assertEquals(12340000, read(new ByteArrayInputStream(export(model))).plantCode);

        // leading zeros: the first four digits are 0012
        model.plantCode = 123456;
        assertEquals(120000, read(new ByteArrayInputStream(export(model))).plantCode);
    }
}
