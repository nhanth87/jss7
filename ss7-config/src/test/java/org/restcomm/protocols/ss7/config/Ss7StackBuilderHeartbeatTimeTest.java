/*
 * jSS7 :: ss7-config
 */
package org.restcomm.protocols.ss7.config;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import junit.framework.TestCase;

import org.mobicents.protocols.api.Management;
import org.restcomm.protocols.ss7.m3ua.impl.M3UAManagementImpl;
import org.restcomm.protocols.ss7.ss7ext.Ss7ExtInterfaceImpl;

/**
 * The builder used to ignore {@code m3ua.heartbeatTime}: the stack kept its 10 s default,
 * so a link whose packets were dropped was only taken out of its AS after 30 s.
 */
public class Ss7StackBuilderHeartbeatTimeTest extends TestCase {

    private M3UAManagementImpl m3ua;

    @Override
    protected void setUp() throws Exception {
        Path dir = Files.createTempDirectory("ss7-config-heartbeat");
        m3ua = new M3UAManagementImpl("heartbeat-test", null, new Ss7ExtInterfaceImpl());
        m3ua.setPersistDir(dir.toString());
        m3ua.setTransportManagement((Management) Proxy.newProxyInstance(
                Management.class.getClassLoader(), new Class<?>[] {Management.class},
                (proxy, method, args) -> {
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) {
                        return false;
                    }
                    if (type == int.class) {
                        return 0;
                    }
                    if (type == long.class) {
                        return 0L;
                    }
                    return null;
                }));
        m3ua.start();
    }

    @Override
    protected void tearDown() throws Exception {
        m3ua.stop();
    }

    private static Ss7Config.M3ua m3uaConfig(int heartbeatTime) {
        return new Ss7Config.M3ua(heartbeatTime, 1, List.of(), List.of());
    }

    public void testStackKeepsItsDefaultWithoutTheKey() throws Exception {
        int stackDefault = m3ua.getHeartbeatTime();
        Ss7StackBuilder.applyHeartbeatTime(m3ua, m3uaConfig(0));
        assertEquals(stackDefault, m3ua.getHeartbeatTime());
    }

    public void testConfiguredHeartbeatTimeReachesTheStack() throws Exception {
        Ss7StackBuilder.applyHeartbeatTime(m3ua, m3uaConfig(2000));
        assertEquals(2000, m3ua.getHeartbeatTime());
    }

    public void testStackFloorOfOneSecondApplies() throws Exception {
        Ss7StackBuilder.applyHeartbeatTime(m3ua, m3uaConfig(200));
        assertEquals(1000, m3ua.getHeartbeatTime());
    }
}
