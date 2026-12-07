package org.restcomm.protocols.ss7.tcap;

import static org.testng.Assert.assertEquals;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.mobicents.protocols.asn.AsnOutputStream;
import org.restcomm.protocols.ss7.indicator.RoutingIndicator;
import org.restcomm.protocols.ss7.sccp.impl.SccpHarness;
import org.restcomm.protocols.ss7.sccp.message.SccpDataMessage;
import org.restcomm.protocols.ss7.sccp.parameter.SccpAddress;
import org.restcomm.protocols.ss7.tcap.api.TCListener;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.Dialog;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.TCBeginIndication;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.TCContinueIndication;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.TCEndIndication;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.TCNoticeIndication;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.TCPAbortIndication;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.TCUniIndication;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.TCUserAbortIndication;
import org.restcomm.protocols.ss7.tcap.asn.TcapFactory;
import org.restcomm.protocols.ss7.tcap.asn.Utils;
import org.restcomm.protocols.ss7.tcap.asn.comp.Invoke;
import org.restcomm.protocols.ss7.tcap.asn.comp.TCBeginMessage;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/**
 * The TCAP user's overload control: an incoming TC-BEGIN the admission hook refuses
 * creates no dialog and reaches no listener; the peer gets a P-Abort. Decided per
 * dialog, so the user admits exactly what it can serve.
 *
 * @author Tran Nhan
 */
public class TcapDialogAdmissionTest extends SccpHarness {

    private TCAPStackImpl stack;
    private SccpAddress localAddress;
    private SccpAddress peerAddress;

    @BeforeClass
    public void setUpClass() {
        this.sccpStack1Name = "TcapDialogAdmissionTestSccpStack1";
        this.sccpStack2Name = "TcapDialogAdmissionTestSccpStack2";
    }

    private static final String W2_PROP = "ss7.tcap.w2Scheduler.enabled";
    private String previousW2;

    @BeforeMethod
    public void setUp() throws Exception {
        // Process inbound PDUs inline so "no dialog was created" is exact.
        previousW2 = System.getProperty(W2_PROP);
        System.setProperty(W2_PROP, "false");
        super.setUp();
        localAddress = super.parameterFactory.createSccpAddress(RoutingIndicator.ROUTING_BASED_ON_DPC_AND_SSN, null, 1, 8);
        peerAddress = super.parameterFactory.createSccpAddress(RoutingIndicator.ROUTING_BASED_ON_DPC_AND_SSN, null, 2, 8);
        this.stack = new TCAPStackImpl("TcapDialogAdmission", this.sccpProvider1, 8);
        this.stack.start();
        this.stack.setInvokeTimeout(0);
        this.stack.setDialogIdleTimeout(60000);
    }

    @AfterMethod
    public void tearDown() {
        if (this.stack != null) {
            this.stack.stop();
        }
        super.tearDown();
        if (previousW2 == null) {
            System.clearProperty(W2_PROP);
        } else {
            System.setProperty(W2_PROP, previousW2);
        }
    }

    @Test(groups = { "functional.flow" })
    public void aRefusedBeginCreatesNoDialogAndReachesNoListener() throws Exception {
        TCAPProviderImpl provider = (TCAPProviderImpl) this.stack.getProvider();
        Probe probe = new Probe();
        provider.addTCListener(probe);
        AtomicInteger asked = new AtomicInteger();
        provider.setDialogAdmission(() -> {
            asked.incrementAndGet();
            return false;
        });

        provider.onMessage(beginFromPeer(9001L));

        assertEquals(asked.get(), 1, "asked once per BEGIN");
        assertEquals(probe.begins.get(), 0, "the user must not see a refused dialog");
        assertEquals(provider.getCurrentDialogsCount(), 0, "no dialog for a refused BEGIN");
    }

    @Test(groups = { "functional.flow" })
    public void admissionIsDecidedPerDialog() throws Exception {
        TCAPProviderImpl provider = (TCAPProviderImpl) this.stack.getProvider();
        Probe probe = new Probe();
        provider.addTCListener(probe);
        AtomicBoolean busy = new AtomicBoolean(true);
        provider.setDialogAdmission(() -> !busy.get());

        provider.onMessage(beginFromPeer(9101L));
        assertEquals(probe.begins.get(), 0);

        busy.set(false);                                   // the user caught up
        provider.onMessage(beginFromPeer(9102L));
        assertEquals(probe.begins.get(), 1, "accepted as soon as the user says so");
        assertEquals(provider.getCurrentDialogsCount(), 1);
    }

    @Test(groups = { "functional.flow" })
    public void withoutAHookEveryDialogIsAccepted() throws Exception {
        TCAPProviderImpl provider = (TCAPProviderImpl) this.stack.getProvider();
        Probe probe = new Probe();
        provider.addTCListener(probe);

        provider.onMessage(beginFromPeer(9201L));

        assertEquals(probe.begins.get(), 1);
    }

    /** A broken load signal must not become a node that refuses everything. */
    @Test(groups = { "functional.flow" })
    public void aThrowingHookAdmitsTheDialog() throws Exception {
        TCAPProviderImpl provider = (TCAPProviderImpl) this.stack.getProvider();
        Probe probe = new Probe();
        provider.addTCListener(probe);
        provider.setDialogAdmission(() -> {
            throw new IllegalStateException("load signal unavailable");
        });

        provider.onMessage(beginFromPeer(9301L));

        assertEquals(probe.begins.get(), 1);
    }

    private SccpDataMessage beginFromPeer(long peerOtid) throws Exception {
        TCBeginMessage begin = TcapFactory.createTCBeginMessage();
        begin.setOriginatingTransactionId(Utils.encodeTransactionId(peerOtid, this.stack.getSwapTcapIdBytes()));
        AsnOutputStream aos = new AsnOutputStream();
        begin.encode(aos);
        SccpDataMessage msg = super.sccpProvider1.getMessageFactory().createDataMessageClass1(localAddress, peerAddress,
                aos.toByteArray(), 0, 8, false, null, null);
        msg.setIncomingOpc(peerAddress.getSignalingPointCode());
        return msg;
    }

    private static final class Probe implements TCListener {
        final AtomicInteger begins = new AtomicInteger();

        @Override
        public void onTCUni(TCUniIndication ind) {
        }

        @Override
        public void onTCBegin(TCBeginIndication ind) {
            begins.incrementAndGet();
        }

        @Override
        public void onTCContinue(TCContinueIndication ind) {
        }

        @Override
        public void onTCEnd(TCEndIndication ind) {
        }

        @Override
        public void onTCUserAbort(TCUserAbortIndication ind) {
        }

        @Override
        public void onTCPAbort(TCPAbortIndication ind) {
        }

        @Override
        public void onTCNotice(TCNoticeIndication ind) {
        }

        @Override
        public void onDialogReleased(Dialog d) {
        }

        @Override
        public void onInvokeTimeout(Invoke invoke) {
        }

        @Override
        public void onDialogTimeout(Dialog d) {
        }
    }
}
