package com.bryan.order.client;

import com.bryan.order.dto.AccountDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "account-service", url = "${services.account.url}")
public interface AccountClient {

    @GetMapping("/api/accounts/{id}")
    AccountDTO getAccount(@PathVariable("id") Integer id);

    @GetMapping("/api/accounts/{id}/exists")
    Boolean existsAccount(@PathVariable("id") Integer id);
}
