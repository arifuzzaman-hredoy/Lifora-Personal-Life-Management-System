package com.lifora.api.routine;

import com.lifora.api.common.ApiException;
import com.lifora.api.common.OwnedCrudService;
import com.lifora.api.common.OwnedRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;

@Service
public class ActivityService extends OwnedCrudService<Activity> {
    public ActivityService(ActivityRepository repo, Validator validator) {
        super(repo, validator);
    }

    @Override
    protected void validate(Activity activity) {
        super.validate(activity);
        if (activity.getStartTime() != null && activity.getEndTime() != null && !activity.getEndTime().isAfter(activity.getStartTime())) {
            throw ApiException.badRequest("End time must be after start time");
        }
    }
}
