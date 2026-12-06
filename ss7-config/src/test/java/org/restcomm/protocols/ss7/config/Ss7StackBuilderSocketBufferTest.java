package org.restcomm.protocols.ss7.config;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import junit.framework.TestCase;

import org.mobicents.protocols.api.Management;

/**
 * Every association gets explicit socket buffers. Left to the kernel, SCTP sends through a
 * 16 KiB buffer: at 2,000 dialogs/s it filled, the association went into outgoing
 * congestion and SCCP dropped messages while both peers sat idle.
 */
public class Ss7StackBuilderSocketBufferTest extends TestCase {

    private static Map<String, Object> applied(Integer send, Integer receive) {
        Map<String, Object> set = new HashMap<>();
        Management sctp = (Management) Proxy.newProxyInstance(Management.class.getClassLoader(),
                new Class<?>[] {Management.class}, (p, m, a) -> {
                    if (m.getName().startsWith("setOptionSo")) {
                        set.put(m.getName(), a[0]);
                        return null;
                    }
                    throw new UnsupportedOperationException(m.getName());
                });
        Ss7Config.Sctp s = new Ss7Config.Sctp(1000, 8, 256, 256, List.of(), "NETTY_KERNEL", null, null, null,
                null, send, receive);
        Ss7StackBuilder.applySocketBuffers(sctp, s);
        return set;
    }

    public void testUnsetBuffersGetTheSignallingDefaultNotTheKernels16KiB() {
        Map<String, Object> set = applied(null, null);
        assertEquals(Ss7StackBuilder.DEFAULT_SCTP_SOCKET_BUFFER, set.get("setOptionSoSndbuf"));
        assertEquals(Ss7StackBuilder.DEFAULT_SCTP_SOCKET_BUFFER, set.get("setOptionSoRcvbuf"));
    }

    public void testConfiguredSizesAreUsedAndZeroMeansTheKernelDefault() {
        Map<String, Object> set = applied(1_048_576, 0);
        assertEquals(1_048_576, set.get("setOptionSoSndbuf"));
        assertTrue(set.containsKey("setOptionSoRcvbuf"));
        assertNull(set.get("setOptionSoRcvbuf"));
    }

    public void testANegativeSizeIsRejected() {
        try {
            applied(-1, null);
            fail("negative buffer accepted");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    public void testTheLoaderReadsTheBuffersFromJson() {
        Ss7Config cfg = Ss7ConfigLoader.parse("""
            {
              "sctp": {
                "backend": "NETTY_KERNEL",
                "sendBuffer": 2097152,
                "receiveBuffer": 0,
                "links": [ { "name": "L1", "local": "10.0.0.1:8013", "peer": "10.0.0.2:8014" } ]
              },
              "sccp": { "localPoints": [ { "pc": 1, "networkId": 0 } ], "routing": [] },
              "services": [ { "name": "ussd", "ssn": 147, "protocol": "map" } ]
            }
            """);
        assertEquals(Integer.valueOf(2_097_152), cfg.sctp().sendBuffer());
        assertEquals(Integer.valueOf(0), cfg.sctp().receiveBuffer());
    }
}
