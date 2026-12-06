package org.restcomm.protocols.ss7.config;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import junit.framework.TestCase;

import org.mobicents.protocols.api.Association;
import org.mobicents.protocols.api.Management;
import org.mobicents.protocols.api.Server;

/**
 * Persisted SCTP state can hold an endpoint this node took over from a crashed peer — a
 * server with its association — that the node's own config does not have. The sweep
 * removed the orphan server before its association, which the SCTP stack refuses
 * ("Server=linkB-srv has Associations"), so the restarted node never came up.
 */
public class Ss7StackBuilderOrphanSweepTest extends TestCase {

    /** A Management that enforces the real rule: a server with associations cannot go. */
    private static final class FakeSctp {
        final Map<String, List<String>> servers = new LinkedHashMap<>();   // server -> its associations
        final Map<String, Association> associations = new LinkedHashMap<>();
        final List<String> calls = new ArrayList<>();

        void server(String name, String... assocs) {
            servers.put(name, new ArrayList<>(List.of(assocs)));
            for (String a : assocs) {
                associations.put(a, (Association) Proxy.newProxyInstance(Association.class.getClassLoader(),
                        new Class<?>[] {Association.class}, (p, m, args) -> m.getName().equals("getName") ? a : null));
            }
        }

        Management management() {
            return (Management) Proxy.newProxyInstance(Management.class.getClassLoader(),
                    new Class<?>[] {Management.class}, (p, m, a) -> switch (m.getName()) {
                        case "getServers" -> servers.keySet().stream().map(this::serverView).toList();
                        case "getAssociations" -> Map.copyOf(associations);
                        case "stopServer", "stopAssociation" -> null;
                        case "removeAssociation" -> {
                            String name = (String) a[0];
                            calls.add("removeAssociation " + name);
                            associations.remove(name);
                            servers.values().forEach(list -> list.remove(name));
                            yield null;
                        }
                        case "removeServer" -> {
                            String name = (String) a[0];
                            calls.add("removeServer " + name);
                            if (!servers.get(name).isEmpty()) {
                                throw new Exception("Server=" + name
                                        + " has Associations. Remove all those Associations before removing Server");
                            }
                            servers.remove(name);
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(m.getName());
                    });
        }

        private Server serverView(String name) {
            return (Server) Proxy.newProxyInstance(Server.class.getClassLoader(), new Class<?>[] {Server.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getName" -> name;
                        case "getAssociations" -> List.copyOf(servers.getOrDefault(name, List.of()));
                        default -> throw new UnsupportedOperationException(m.getName());
                    });
        }
    }

    private static Ss7Config.Link serverLink(String name) {
        return new Ss7Config.Link(name, "10.0.0.1:8011", "10.0.0.9:9101", null, "sctp", "server", null, null, null);
    }

    public void testATakenOverEndpointLeftInPersistedStateIsSweptAndTheBuildGoesOn() throws Exception {
        FakeSctp sctp = new FakeSctp();
        sctp.server("linkA-srv", "linkA");          // this node's own endpoint (in the config)
        sctp.server("linkB-srv", "linkB");          // the peer's endpoint, taken over before a crash

        Ss7StackBuilder.sweepOrphans(sctp.management(), List.of(serverLink("linkA")));

        assertEquals(List.of("linkA-srv"), List.copyOf(sctp.servers.keySet()));
        assertEquals(List.of("linkA"), List.copyOf(sctp.associations.keySet()));
        assertEquals(List.of("removeAssociation linkB", "removeServer linkB-srv"), sctp.calls);
    }

    public void testAnOrphanServerOwningAnAssociationNameTheConfigReusesStillGoes() throws Exception {
        FakeSctp sctp = new FakeSctp();
        sctp.server("old-srv", "linkA");            // linkA now belongs to linkA-srv in the config

        Ss7StackBuilder.sweepOrphans(sctp.management(), List.of(serverLink("linkA")));

        assertTrue(sctp.servers.isEmpty());
        assertEquals(List.of("removeAssociation linkA", "removeServer old-srv"), sctp.calls);
    }
}
