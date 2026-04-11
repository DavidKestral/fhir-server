package com.prelab.fhir.service;

import com.prelab.fhir.model.BaseResourceEntity;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ResourceServiceRouter {

    private final List<ResourceService<? extends BaseResourceEntity>> services;
    private final Map<String, ResourceService<? extends BaseResourceEntity>> serviceMap = new HashMap<>();

    public ResourceServiceRouter(List<ResourceService<? extends BaseResourceEntity>> services) {
        this.services = services;
    }

    @PostConstruct
    void init() {
        for (var service : services) {
            serviceMap.put(service.getResourceType(), service);
        }
    }

    @SuppressWarnings("unchecked")
    public <E extends BaseResourceEntity> ResourceService<E> getService(String resourceType) {
        return (ResourceService<E>) serviceMap.get(resourceType);
    }
}
