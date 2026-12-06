/*
 * jSS7 :: ss7-config
 */
package org.restcomm.protocols.ss7.config;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import junit.framework.TestCase;

import org.restcomm.protocols.ss7.tcap.api.TCAPStack;

/**
 * The builder used to ignore {@code tcap.dialogIdRangeStart/End}: every node allocated
 * OTIDs from 1, so two nodes sharing a point code collided on dialog ids.
 */
public class Ss7StackBuilderDialogIdRangeTest extends TestCase {

    /** A TCAP stack that, like TCAPStackImpl, checks start &lt; end on every setter. */
    private static final class Tcap {
        long start = 1;
        long end = Integer.MAX_VALUE;
        final List<String> calls = new ArrayList<>();

        TCAPStack proxy() {
            return (TCAPStack) Proxy.newProxyInstance(TCAPStack.class.getClassLoader(),
                    new Class<?>[] {TCAPStack.class}, (p, m, a) -> switch (m.getName()) {
                        case "getDialogIdRangeStart" -> start;
                        case "getDialogIdRangeEnd" -> end;
                        case "setDialogIdRangeStart" -> {
                            check((long) a[0], end);
                            start = (long) a[0];
                            calls.add("start=" + start);
                            yield null;
                        }
                        case "setDialogIdRangeEnd" -> {
                            check(start, (long) a[0]);
                            end = (long) a[0];
                            calls.add("end=" + end);
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(m.getName());
                    });
        }

        private static void check(long s, long e) {
            if (s >= e) {
                throw new IllegalArgumentException("start >= end: " + s + " >= " + e);
            }
        }
    }

    private static Ss7Config.Tcap range(long start, long end) {
        return new Ss7Config.Tcap(30000, 15000, 200000, start, end, false, false);
    }

    public void testSecondNodeRangeIsApplied() throws Exception {
        Tcap tcap = new Tcap();
        Ss7StackBuilder.applyDialogIdRange(tcap.proxy(), range(1_000_000_001L, 2_000_000_000L));
        assertEquals(1_000_000_001L, tcap.start);
        assertEquals(2_000_000_000L, tcap.end);
    }

    public void testRangeAboveTheCurrentEndSetsTheEndFirst() throws Exception {
        Tcap tcap = new Tcap();
        tcap.end = 500_000;
        Ss7StackBuilder.applyDialogIdRange(tcap.proxy(), range(1_000_000L, 2_000_000L));
        assertEquals(List.of("end=2000000", "start=1000000"), tcap.calls);
    }

    public void testZeroRangeKeepsTheTcapDefaults() throws Exception {
        Tcap tcap = new Tcap();
        Ss7StackBuilder.applyDialogIdRange(tcap.proxy(), range(0, 0));
        assertTrue(tcap.calls.isEmpty());
    }

    public void testInvertedRangeIsRejected() throws Exception {
        Tcap tcap = new Tcap();
        try {
            Ss7StackBuilder.applyDialogIdRange(tcap.proxy(), range(2_000_000L, 1_000_000L));
            fail("an inverted range must be refused");
        } catch (Ss7ConfigException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("dialogIdRange"));
        }
        assertTrue(tcap.calls.isEmpty());
    }
}
