package org.restcomm.protocols.ss7.map.load.ussd;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import com.google.common.util.concurrent.RateLimiter;

import org.testng.annotations.Test;

/**
 * The warm-up used to start at 1 dialog/s: each of the 8 initiator threads reserved a permit
 * one second after the previous one, the creation rate stayed near zero for 8 s while the ramp
 * thought it was at 30%, and the full target then hit a cold peer at once (5,000/s run,
 * 2026-12-05).
 */
public class ClientRampTest {

    @Test
    public void floorIsOnePercentOfTheTargetOrOnePermitPerInitiator() {
        assertEquals(Client.rampFloor(5000, 8), 50.0);
        assertEquals(Client.rampFloor(500, 8), 8.0);
        assertEquals(Client.rampFloor(4, 8), 4.0, "never above the target");
        assertEquals(Client.rampFloor(5000, 0), 50.0);
    }

    @Test
    public void reservationsOfEveryInitiatorAtTheFloorSpanAtMostOneSecond() {
        int threads = 8;
        RateLimiter limiter = RateLimiter.create(Client.rampFloor(500, threads));
        double waited = 0;
        for (int i = 0; i < threads; i++) {
            waited = limiter.acquire();
        }
        assertTrue(waited <= 1.0, "last initiator waited " + waited + " s");
    }
}
