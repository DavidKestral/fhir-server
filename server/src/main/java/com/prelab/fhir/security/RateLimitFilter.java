package com.prelab.fhir.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.util.OperationOutcomeBuilder;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Order(2)
@EnableScheduling
public class RateLimitFilter implements Filter {

    private static final int MAX_REQUESTS_PER_MINUTE = 300;
    private final ConcurrentHashMap<String, AtomicInteger> counters = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    public RateLimitFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        String clientIp = httpRequest.getRemoteAddr();
        AtomicInteger counter = counters.computeIfAbsent(clientIp, k -> new AtomicInteger(0));

        if (counter.incrementAndGet() > MAX_REQUESTS_PER_MINUTE) {
            HttpServletResponse httpResponse = (HttpServletResponse) response;
            httpResponse.setStatus(429);
            httpResponse.setContentType("application/fhir+json; charset=utf-8");
            objectMapper.writeValue(httpResponse.getOutputStream(),
                OperationOutcomeBuilder.error("throttled", "Rate limit exceeded. Maximum " +
                    MAX_REQUESTS_PER_MINUTE + " requests per minute"));
            return;
        }

        chain.doFilter(request, response);
    }

    @Scheduled(fixedRate = 60000)
    public void resetCounters() {
        counters.clear();
    }
}
