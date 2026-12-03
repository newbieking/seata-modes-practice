package com.practice.seata.tcc.account;

import org.apache.seata.core.context.RootContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@SpringBootApplication
public class TccAccountApplication {

    public static void main(String[] args) {
        SpringApplication.run(TccAccountApplication.class, args);
    }

    @Bean
    public OncePerRequestFilter seataXidFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
                    throws ServletException, IOException {
                String xid = request.getHeader(RootContext.KEY_XID);
                boolean bound = false;
                if (xid != null && !xid.isBlank()) {
                    RootContext.bind(xid);
                    bound = true;
                }
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    if (bound) {
                        RootContext.unbind();
                    }
                }
            }
        };
    }
}
