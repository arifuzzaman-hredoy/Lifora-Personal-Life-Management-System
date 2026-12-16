package com.lifora.api.personal;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/journal-entries")
public class JournalEntryController extends BaseOwnedController<JournalEntry> {
    public JournalEntryController(JournalEntryRepository repo, Validator validator) {
        super(repo, validator);
    }
}
