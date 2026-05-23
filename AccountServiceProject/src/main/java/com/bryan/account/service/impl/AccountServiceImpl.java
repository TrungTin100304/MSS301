package com.bryan.account.service.impl;

import com.bryan.account.dto.AccountDTO;
import com.bryan.account.entity.Account;
import com.bryan.account.repository.AccountRepository;
import com.bryan.account.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;

    @Override
    public Optional<Account> findById(Integer id) {
        return accountRepository.findById(id);
    }

    @Override
    public AccountDTO getAccountById(Integer id) {
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Account not found with id: " + id));
        String roleName = account.getRole() != null ? account.getRole().getRoleName() : null;
        return new AccountDTO(
                account.getAccountId(),
                account.getAccountName(),
                account.getEmail(),
                roleName
        );
    }

    @Override
    public boolean existsById(Integer id) {
        return accountRepository.existsById(id);
    }
}
