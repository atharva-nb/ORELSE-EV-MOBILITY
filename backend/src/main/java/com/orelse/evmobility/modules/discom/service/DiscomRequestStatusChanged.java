package com.orelse.evmobility.modules.discom.service;

import java.util.UUID;

/** Published inside the transaction whenever a DISCOM request changes status (consumed by the Host lifecycle). */
public record DiscomRequestStatusChanged(UUID requestId, String fromStatus, String toStatus, String comment) { }
