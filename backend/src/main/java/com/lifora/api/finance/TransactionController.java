package com.lifora.api.finance;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController extends BaseOwnedController<Transaction> {
    public TransactionController(TransactionRepository repo, Validator validator) {
        super(repo, validator);
    }
}
