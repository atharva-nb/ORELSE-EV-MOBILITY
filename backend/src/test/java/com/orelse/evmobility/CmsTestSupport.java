package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.integration.common.service.WebhookVerifier;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/** Signed CMS / Finance webhooks for tests: the only way connector status and session confirmations enter ORELSE. */
public final class CmsTestSupport {

    public static final String CMS_SECRET = "test-cms-webhook-secret";
    public static final String FINANCE_SECRET = "test-finance-webhook-secret";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private CmsTestSupport() { }

    public static ResultActions signed(MockMvc mvc, String path, String secret, String json, String eventId) throws Exception {
        long ts = Instant.now().getEpochSecond();
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json)
                .header(WebhookVerifier.TIMESTAMP_HEADER, String.valueOf(ts))
                .header(WebhookVerifier.SIGNATURE_HEADER, "sha256=" + WebhookVerifier.sign(secret, ts + "." + json))
                .header(WebhookVerifier.EVENT_ID_HEADER, eventId != null ? eventId : UUID.randomUUID().toString()));
    }

    public static void status(MockMvc mvc, Connector c, String status) throws Exception {
        status(mvc, c.getCharger().getCmsChargerId(), c.getConnectorIndex(), status, Instant.now());
    }

    public static void status(MockMvc mvc, String cmsId, int idx, String status, Instant at) throws Exception {
        signed(mvc, "/api/v1/integration/cms/status-notification", CMS_SECRET, String.format(
                "{\"cmsChargerId\":\"%s\",\"connectorIndex\":%d,\"status\":\"%s\",\"timestamp\":\"%s\"}", cmsId, idx, status, at), null)
                .andExpect(MockMvcResultMatchers.status().is2xxSuccessful());
    }

    public static void start(MockMvc mvc, Connector c, String txId, String meterStart) throws Exception {
        signed(mvc, "/api/v1/integration/cms/session-event", CMS_SECRET, String.format(
                "{\"eventType\":\"START\",\"cmsChargerId\":\"%s\",\"connectorIndex\":%d,\"cmsTransactionId\":\"%s\",\"meterReadingKwh\":%s,\"timestamp\":\"%s\"}",
                c.getCharger().getCmsChargerId(), c.getConnectorIndex(), txId, meterStart, Instant.now()), null)
                .andExpect(MockMvcResultMatchers.status().is2xxSuccessful());
    }

    public static void meter(MockMvc mvc, Connector c, String txId, String energyMeter, String powerKw, Instant at) throws Exception {
        signed(mvc, "/api/v1/integration/cms/meter-values", CMS_SECRET, String.format(
                "{\"cmsChargerId\":\"%s\",\"connectorIndex\":%d,\"cmsTransactionId\":\"%s\",\"energyMeterKwh\":%s,\"activePowerKw\":%s,\"timestamp\":\"%s\"}",
                c.getCharger().getCmsChargerId(), c.getConnectorIndex(), txId, energyMeter, powerKw, at), null)
                .andExpect(MockMvcResultMatchers.status().is2xxSuccessful());
    }

    public static void stop(MockMvc mvc, Connector c, String txId, String meterStop) throws Exception {
        signed(mvc, "/api/v1/integration/cms/session-event", CMS_SECRET, String.format(
                "{\"eventType\":\"STOP\",\"cmsChargerId\":\"%s\",\"connectorIndex\":%d,\"cmsTransactionId\":\"%s\",\"meterReadingKwh\":%s,\"timestamp\":\"%s\"}",
                c.getCharger().getCmsChargerId(), c.getConnectorIndex(), txId, meterStop, Instant.now()), null)
                .andExpect(MockMvcResultMatchers.status().is2xxSuccessful());
    }

    /** CMS transaction id of a session JSON response ($.data.cmsTransactionId). */
    public static String txId(String responseJson) throws Exception {
        JsonNode n = MAPPER.readTree(responseJson).get("data");
        return n.get("cmsTransactionId").asText();
    }

    /** Full CMS-confirmed cycle after a start request: START event, stop request is the caller's, then STOP event. */
    public static void confirmStart(MockMvc mvc, Connector c, String startResponseJson) throws Exception {
        start(mvc, c, txId(startResponseJson), "100.000");
    }
}
