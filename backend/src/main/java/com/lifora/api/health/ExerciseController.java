package com.lifora.api.health;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/exercises")
@RequiredArgsConstructor
public class ExerciseController {
    private final ExerciseRepository exerciseRepository;

    @GetMapping
    public List<Exercise> list() {
        return exerciseRepository.findAll(Sort.by(Sort.Direction.ASC, "category", "name"));
    }
}
