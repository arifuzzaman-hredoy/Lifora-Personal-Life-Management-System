package com.lifora.api.routine;

import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.routine.RoutineDtos.LogRequest;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/activities")
public class ActivityController extends BaseOwnedController<Activity> {
    private final RoutineService routineService;

    public ActivityController(ActivityService service, RoutineService routineService) {
        super(service);
        this.routineService = routineService;
    }

    @PostMapping("/{id}/log")
    public ResponseEntity<ActivityLog> log(@PathVariable Long id, @RequestBody LogRequest request, @AuthenticationPrincipal AuthUser user) {
        ActivityLog log = routineService.log(user.id(), id, request);
        return log == null ? ResponseEntity.status(HttpStatus.NO_CONTENT).build() : ResponseEntity.ok(log);
    }
}
