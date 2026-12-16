package com.lifora.api.finance;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/categories")
public class FinanceCategoryController extends BaseOwnedController<FinanceCategory> {
    public FinanceCategoryController(FinanceCategoryRepository repo, Validator validator) {
        super(repo, validator);
    }
}
