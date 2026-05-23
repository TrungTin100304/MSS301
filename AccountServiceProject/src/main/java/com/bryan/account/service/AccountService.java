package com.bryan.account.service;

import com.bryan.account.dto.AccountDTO;
import com.bryan.account.entity.Account;

import java.util.Optional;

public interface AccountService {
    Optional<Account> findById(Integer id);

    AccountDTO getAccountById(Integer id);

    boolean existsById(Integer id);
}
