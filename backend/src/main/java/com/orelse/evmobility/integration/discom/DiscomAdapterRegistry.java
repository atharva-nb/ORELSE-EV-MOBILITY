package com.orelse.evmobility.integration.discom;

import com.orelse.evmobility.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class DiscomAdapterRegistry {

    private final Map<String, DiscomAdapter> adapters;

    public DiscomAdapterRegistry(List<DiscomAdapter> adapters) {
        this.adapters = adapters.stream().collect(Collectors.toMap(DiscomAdapter::type, Function.identity()));
    }

    public boolean isAvailable(String type) {
        return adapters.containsKey(type);
    }

    public DiscomAdapter get(String type) {
        DiscomAdapter adapter = adapters.get(type);
        if (adapter == null) {
            throw new BadRequestException("No implementation exists for DISCOM adapter type " + type
                    + ". Only MANUAL is available until an official DISCOM interface specification and credentials are provided.");
        }
        return adapter;
    }
}
