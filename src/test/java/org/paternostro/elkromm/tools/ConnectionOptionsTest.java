package org.paternostro.elkromm.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Iterator;
import java.util.Map;

import org.junit.Test;

/**
 * Tests of {@link ConnectionOptions}.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 * 
 * @author Anthrop\c Claude Sonnet 5.5
 */
public class ConnectionOptionsTest
{
    private static void assertRejected(String spec, String expectedInMessage)
    {
        try {
            ConnectionOptions.parse(spec);
            fail("\"" + spec + "\" should have been rejected");
        } catch (IllegalArgumentException e) {
            assertTrue("Unexpected message: " + e.getMessage(), e.getMessage().contains(expectedInMessage));
        }
    }

    @Test
    public void testDefaults()
    {
        ConnectionOptions   co = ConnectionOptions.defaults();

        assertEquals(ConnectionOptions.DEFAULT_CONNECT_TIMEOUT, co.getConnectTimeout());
        assertEquals(ConnectionOptions.DEFAULT_READ_TIMEOUT, co.getReadTimeout());
        assertEquals(ConnectionOptions.DEFAULT_KEEP_ALIVE, co.isKeepAlive());
    }

    @Test
    public void testSecondsByDefault()
    {
        ConnectionOptions   co = ConnectionOptions.parse("connect_timeout=10,read_timeout=20");

        assertEquals(10000, co.getConnectTimeout());
        assertEquals(20000, co.getReadTimeout());
        assertEquals(ConnectionOptions.DEFAULT_KEEP_ALIVE, co.isKeepAlive());
    }

    @Test
    public void testUnits()
    {
        ConnectionOptions   co = ConnectionOptions.parse("connect_timeout=5s,read_timeout=1500ms");

        assertEquals(5000, co.getConnectTimeout());
        assertEquals(1500, co.getReadTimeout());
    }

    @Test
    public void testZeroDisablesTimeouts()
    {
        ConnectionOptions   co = ConnectionOptions.parse("connect_timeout=0,read_timeout=0ms");

        assertEquals(0, co.getConnectTimeout());
        assertEquals(0, co.getReadTimeout());
    }

    @Test
    public void testMissingKeysKeepDefaults()
    {
        ConnectionOptions   co = ConnectionOptions.parse("read_timeout=7");

        assertEquals(ConnectionOptions.DEFAULT_CONNECT_TIMEOUT, co.getConnectTimeout());
        assertEquals(7000, co.getReadTimeout());
    }

    @Test
    public void testKeepAlive()
    {
        assertTrue(ConnectionOptions.parse("keep_alive=true").isKeepAlive());
        assertTrue(ConnectionOptions.parse("keep_alive=TRUE").isKeepAlive());
        assertFalse(ConnectionOptions.parse("keep_alive=false").isKeepAlive());
    }

    @Test
    public void testSpacesAndCase()
    {
        ConnectionOptions   co = ConnectionOptions.parse(" Connect_Timeout = 3 , keep_alive = true ");

        assertEquals(3000, co.getConnectTimeout());
        assertTrue(co.isKeepAlive());
    }

    @Test
    public void testRejectsMalformedLists()
    {
        assertRejected("", "empty");
        assertRejected("   ", "empty");
        assertRejected("connect_timeout", "key=value");
        assertRejected("=5", "missing key");
        assertRejected("connect_timeout=", "missing value");
        assertRejected("connect_timeout=5,", "key=value");
        assertRejected("connect_timeout=5,connect_timeout=6", "more than once");
    }

    @Test
    public void testRejectsUnknownKey()
    {
        assertRejected("conect_timeout=5", "unknown option \"conect_timeout\"");
    }

    @Test
    public void testRejectsInvalidValues()
    {
        assertRejected("connect_timeout=abc", "invalid duration");
        assertRejected("connect_timeout=-1", "invalid duration");
        assertRejected("connect_timeout=1.5", "invalid duration");
        assertRejected("connect_timeout=s", "invalid duration");
        assertRejected("read_timeout=10m", "invalid duration");
        assertRejected("read_timeout=9999999", "too large");
        assertRejected("read_timeout=1234567890", "invalid duration");
        assertRejected("keep_alive=yes", "expected true or false");
    }

    @Test
    public void testParseKeyValuesKeepsOrder()
    {
        Map<String, String> map = ConnectionOptions.parseKeyValues("b=2,a=1,c=3");
        Iterator<String>    it = map.keySet().iterator();

        assertEquals("b", it.next());
        assertEquals("a", it.next());
        assertEquals("c", it.next());
        assertEquals("1", map.get("a"));
    }

    @Test
    public void testValueMayContainEquals()
    {
        assertEquals("x=y", ConnectionOptions.parseKeyValues("k=x=y").get("k"));
    }
}
