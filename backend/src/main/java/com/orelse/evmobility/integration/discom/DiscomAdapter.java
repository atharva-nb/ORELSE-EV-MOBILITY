package com.orelse.evmobility.integration.discom;

/**
 * DISCOM integration SPI (Technical Design V3 §4.3). Each DISCOM is served by exactly one adapter,
 * chosen by discom_integration_configs.adapter_type. Only {@link ManualDiscomAdapter} exists:
 * no DISCOM API specification or credentials have been provided, so no automated submission,
 * status sync or meter fetch is implemented or simulated.
 */
public interface DiscomAdapter {

    String type();

    Capabilities capabilities();

    record Capabilities(boolean submitsElectronically, boolean syncsStatus, boolean fetchesMeterReadings, String description) { }
}
