package com.orelse.evmobility.integration.discom;

import org.springframework.stereotype.Component;

/** Default adapter: DISCOM officers or ORELSE staff record every step in the portal. No external calls. */
@Component
public class ManualDiscomAdapter implements DiscomAdapter {

    @Override
    public String type() {
        return "MANUAL";
    }

    @Override
    public Capabilities capabilities() {
        return new Capabilities(false, false, false,
                "Manual process: requests, decisions and meter readings are recorded in ORELSE by authorized users. "
                        + "No data is exchanged with the DISCOM's systems.");
    }
}
