package com.lifora.api.ai;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owner-scoped CRUD for assistant memories: list, create, update and delete.
 * Deletion is a normal user action here; the assistant itself never deletes memories.
 */
@RestController
@RequestMapping("/api/v1/ai/memories")
public class AiMemoryController extends BaseOwnedController<AiMemory> {
    public AiMemoryController(AiMemoryRepository repo, Validator validator) {
        super(repo, validator);
    }
}
