package com.bishwajeet.payflow.ledger.api;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bishwajeet.payflow.ledger.domain.Account;
import com.bishwajeet.payflow.ledger.domain.EntryDirection;
import com.bishwajeet.payflow.ledger.domain.LedgerEntry;
import com.bishwajeet.payflow.ledger.service.AccountService;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        Account account = accountService.open(request.accountNumber(), request.ownerName(),
                request.currency(), request.openingBalance());
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + account.getAccountNumber()))
                .body(AccountResponse.from(account));
    }

    @GetMapping("/{accountNumber}")
    public AccountResponse get(@PathVariable String accountNumber) {
        return AccountResponse.from(accountService.get(accountNumber));
    }

    @GetMapping("/{accountNumber}/entries")
    public List<EntryResponse> entries(@PathVariable String accountNumber) {
        return accountService.statement(accountNumber).stream().map(EntryResponse::from).toList();
    }

    public record OpenAccountRequest(
            @NotBlank @Size(max = 34) String accountNumber,
            @NotBlank @Size(max = 100) String ownerName,
            @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
            @NotNull @DecimalMin("0.00") BigDecimal openingBalance) {
    }

    public record AccountResponse(String accountNumber, String ownerName, String currency, BigDecimal balance) {
        static AccountResponse from(Account a) {
            return new AccountResponse(a.getAccountNumber(), a.getOwnerName(), a.getCurrency(), a.getBalance());
        }
    }

    public record EntryResponse(UUID paymentId, EntryDirection direction, BigDecimal amount, String currency,
                                Instant createdAt) {
        static EntryResponse from(LedgerEntry e) {
            return new EntryResponse(e.getPaymentId(), e.getDirection(), e.getAmount(), e.getCurrency(),
                    e.getCreatedAt());
        }
    }
}
