package com.kopnus.transfer;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Autentikasi API key + rate limit untuk seluruh request. */
@Component
class ApiKeyFilter extends OncePerRequestFilter {
    private final TransferRepository repo;
    private final RateLimiter limiter;

    ApiKeyFilter(TransferRepository repo, RateLimiter limiter) {
        this.repo = repo;
        this.limiter = limiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String apiKey = request.getHeader("X-API-Key");
        Optional<Long> customer = apiKey == null ? Optional.empty()
                : repo.findCustomerId(Hashes.sha256(apiKey));
        String bucket = customer.map(id -> "customer:" + id).orElse("ip:" + request.getRemoteAddr());

        if (!limiter.tryAcquire(bucket)) {
            response.setHeader("Retry-After", "60");
            reject(response, 429, "Terlalu banyak request");
        } else if (customer.isEmpty()) {
            reject(response, 401, "API key tidak valid");
        } else {
            request.setAttribute("customerId", customer.get());
            chain.doFilter(request, response);
        }
    }

    private void reject(HttpServletResponse response, int status, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"status\":" + status + ",\"detail\":\"" + detail + "\"}");
    }
}
