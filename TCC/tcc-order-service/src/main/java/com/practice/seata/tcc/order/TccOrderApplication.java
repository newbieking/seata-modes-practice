package com.practice.seata.tcc.order;

import org.apache.seata.core.context.RootContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@SpringBootApplication
public class TccOrderApplication {

    public static void main(String[] args) {
        SpringApplication.run(TccOrderApplication.class, args);
    }

    @Bean
    public RestTemplate restTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        ClientHttpRequestInterceptor xidInterceptor = (request, body, execution) -> {
            String xid = RootContext.getXID();
            if (xid != null && !xid.isBlank()) {
                request.getHeaders().add(RootContext.KEY_XID, xid);
            }
            return execution.execute(request, body);
        };
        restTemplate.setInterceptors(List.of(xidInterceptor));
        return restTemplate;
    }
}
