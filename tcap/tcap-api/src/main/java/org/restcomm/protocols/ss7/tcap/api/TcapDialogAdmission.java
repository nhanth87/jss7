package org.restcomm.protocols.ss7.tcap.api;

/**
 * Optional hook asked once for every incoming TC-BEGIN, before the dialog is created.
 * <p>
 * Return {@code false} to refuse the dialog: the peer gets a P-Abort with cause
 * {@code resourceLimitation} and nothing else happens here — no dialog, no listener
 * call, no component decoding. Dialogs already in progress are not affected.
 * <p>
 * This is the TCAP user's overload control. The stack's congestion level
 * ({@code congControl_blockingIncomingTcapMessages}) is re-evaluated once a second and
 * is all-or-nothing in between; this hook decides per dialog from the user's own load
 * signal (a queue length), so the admitted rate follows what the user can serve.
 * <p>
 * It runs on the TCAP ingress thread for every BEGIN: it must be cheap and must not block.
 *
 * @author Tran Nhan
 */
@FunctionalInterface
public interface TcapDialogAdmission {

    /**
     * @return {@code true} to accept the new dialog, {@code false} to refuse it
     */
    boolean admit();
}
