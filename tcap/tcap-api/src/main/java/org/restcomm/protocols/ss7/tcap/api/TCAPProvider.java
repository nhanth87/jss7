
package org.restcomm.protocols.ss7.tcap.api;

import java.io.Serializable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.restcomm.protocols.ss7.sccp.NetworkIdState;
import org.restcomm.protocols.ss7.sccp.parameter.SccpAddress;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.Dialog;
import org.restcomm.protocols.ss7.tcap.api.tc.dialog.events.DraftParsedMessage;

/**
 *
 * @author baranowb
 *
 */
public interface TCAPProvider extends Serializable {

    /**
     * Create new structured dialog.
     *
     * @param sccpCallingPartyAddress - desired local address
     * @param sccpCalledPartyAddress - initial remote address, it can change after first TCContinue.
     * @return
     */
    Dialog getNewDialog(SccpAddress sccpCallingPartyAddress, SccpAddress sccpCalledPartyAddress) throws TCAPException;

    /**
     * Create new structured dialog with predefined local TransactionId.
     * We do not normally invoke this method. Use it only when you need this and only this local TransactionId
     * (for example if we need of recreating a Dialog for which a peer already has in memory)
     * If a Dialog with local TransactionId is already present there will be TCAPException
     *
     * @param sccpCallingPartyAddress - desired local address
     * @param sccpCalledPartyAddress - initial remote address, it can change after first TCContinue.
     * @param localTransactionId - predefined local TransactionId
     * @return
     */
    Dialog getNewDialog(SccpAddress sccpCallingPartyAddress, SccpAddress sccpCalledPartyAddress, Long localTransactionId) throws TCAPException;

    /**
     * Create new unstructured dialog.
     *
     * @param sccpCallingPartyAddress
     * @param sccpCalledPartyAddress
     * @return
     * @throws TCAPException
     */
    Dialog getNewUnstructuredDialog(SccpAddress sccpCallingPartyAddress, SccpAddress sccpCalledPartyAddress) throws TCAPException;

    // /////////////
    // Factories //
    // /////////////

    DialogPrimitiveFactory getDialogPrimitiveFactory();

    ComponentPrimitiveFactory getComponentPrimitiveFactory();

    // /////////////
    // Listeners //
    // /////////////

    void addTCListener(TCListener tcListener);

    void removeTCListener(TCListener tcListener);

    boolean getPreviewMode();

    /**
     * The collection of networkIds that are marked as prohibited or congested.
     *
     * @return The collection of pairs: networkId value - NetworkIdState (prohibited / congested state)
     */
    Map<Integer, NetworkIdState> getNetworkIdStateList();

    /**
     * Returns the state of availability / congestion for a networkId subnetwork. Returns null if there is no info (we need to
     * treat it as available)
     *
     * @param networkId
     * @return
     */
    NetworkIdState getNetworkIdState(int networkId);

    /**
     * Setting of a congestion level for a TCAP user "congObject"
     *
     * @param congestionObject a String with the name of an object
     * @param level a congestion level for this object
     */
    void setUserPartCongestionLevel(String congestionObject, int level);

    /**
     * Returns a congestion level of a Memory congestion monitor
     *
     * @return
     */
    int getMemoryCongestionLevel();

    /**
     * Returns a congestion level of thread Executors for processing of incoming messages
     *
     * @return
     */
    int getExecutorCongestionLevel();

    /**
     * Returns a max congestion level for UserPartCongestion, MemoryCongestion and ExecutorCongestionLevel
     *
     * @return
     */
    int getCumulativeCongestionLevel();

    /**
     * @return current count of active TCAP dialogs
     */
    int getCurrentDialogsCount();

    /**
     * Export a portable snapshot of a live structured dialog (SPIKE for CONTINUE takeover).
     * Returns {@code null} when no dialog exists for {@code localOtid}.
     * <p>
     * Does not remove the dialog from the local {@code dialogs} map.
     *
     * @param localOtid local transaction / dialog id
     * @return snapshot or {@code null}
     */
    TcapDialogSnapshot exportDialog(long localOtid);

    /**
     * Rehydrate a dialog from a snapshot into this provider's {@code dialogs} map
     * (SPIKE for CONTINUE takeover after ownership move).
     * <p>
     * Restores enough state for an inbound TC-CONTINUE / TC-END path to find the
     * dialog (avoids {@code PAbortCauseType.UnrecognizedTxID}). Does <strong>not</strong>
     * restore live invoke operation objects or MAP dialogue state.
     *
     * @param snapshot portable dialog fields
     * @return the rehydrated dialog
     * @throws TCAPException if snapshot is invalid or local OTID is already present
     */
    Dialog importDialog(TcapDialogSnapshot snapshot) throws TCAPException;

    /**
     * Optional resolver for inbound CONTINUE when local OTID is unknown.
     * {@code null} restores default UnrecognizedTxID P-Abort.
     */
    void setMissingDialogResolver(TcapMissingDialogResolver resolver);

    /**
     * @return current missing-dialog resolver, or {@code null}
     */
    TcapMissingDialogResolver getMissingDialogResolver();

    /**
     * ADR 0007 M7 — optional router for inbound CONTINUE / END / ABORT whose
     * DTID is not local. Consulted before the missing-dialog resolver.
     * {@code null} (the default) keeps single-node behaviour.
     */
    default void setInboundDialogRouter(TcapInboundDialogRouter router) {
        throw new UnsupportedOperationException("inbound dialog routing not supported by " + getClass().getName());
    }

    /**
     * @return current inbound dialog router, or {@code null}
     */
    default TcapInboundDialogRouter getInboundDialogRouter() {
        return null;
    }

    /**
     * Optional overload control of the TCAP user: asked for every incoming TC-BEGIN
     * before its dialog is created. {@code null} (the default) accepts every dialog.
     */
    default void setDialogAdmission(TcapDialogAdmission admission) {
        throw new UnsupportedOperationException("dialog admission not supported by " + getClass().getName());
    }

    /**
     * @return current dialog admission hook, or {@code null}
     */
    default TcapDialogAdmission getDialogAdmission() {
        return null;
    }

    /**
     * ADR 0007 M7 — process a PDU that another node received for a dialog this
     * node owns. Behaves like a locally received message except that the
     * inbound dialog router is never consulted, so it cannot be forwarded again.
     */
    default void processForeignPdu(TcapForeignPdu pdu) {
        throw new UnsupportedOperationException("foreign PDU injection not supported by " + getClass().getName());
    }

    /**
     * Parsing of encoded TCAP message for getting only message type, origination/destination dialogId
     *
     * @param data
     * @return
     */
    DraftParsedMessage parseMessageDraft(byte[] data);

    /**
     * @return TCAP Stack
     */

    TCAPStack getStack();

}
