package com.lifora.api.career;

import com.lifora.api.common.ApiException;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/career")
@RequiredArgsConstructor
public class CareerOverviewController {
    private final CareerGoalRepository goalRepository;
    private final CareerSkillRepository skillRepository;
    private final CareerProjectRepository projectRepository;
    private final JobApplicationRepository applicationRepository;
    private final InterviewPrepRepository interviewRepository;
    private final LearningSessionRepository learningRepository;
    private final CertificationRepository certificationRepository;
    private final PreferenceService preferenceService;
    private final GithubService githubService;

    public record CareerOverview(int activeGoals, int skillsTotal, double avgSkillLevel, int projectsActive, int projectsCompleted,
                                 int applicationsTotal, int interviewsScheduled, int offers, int certificationsEarned,
                                 int learningMinutes7d, int learningMinutes30d, List<GithubRepo> githubRepos, String githubError) {}
    public record GithubRepo(String name, String description, String htmlUrl, String language, int stargazersCount, int forksCount, String updatedAt, boolean fork) {}

    @GetMapping("/overview")
    public CareerOverview overview(@AuthenticationPrincipal AuthUser user) {
        ZoneId zone;
        try { zone = ZoneId.of(preferenceService.getOrCreate(user.id()).getTimezone()); } catch (Exception e) { zone = ZoneId.of("Asia/Dhaka"); }
        LocalDate today = LocalDate.now(zone);
        List<CareerSkill> skills = skillRepository.findByUserId(user.id());
        double avgLevel = skills.stream().mapToInt(s -> s.getCurrentLevel() == null ? 0 : s.getCurrentLevel()).average().orElse(0);
        avgLevel = Math.round(avgLevel * 10.0) / 10.0;
        List<LearningSession> learning = learningRepository.findByUserId(user.id());
        int min7 = learning.stream().filter(l -> l.isCompleted() && l.getSessionDate() != null && !l.getSessionDate().isBefore(today.minusDays(6)) && !l.getSessionDate().isAfter(today)).mapToInt(LearningSession::getDurationMinutes).sum();
        int min30 = learning.stream().filter(l -> l.isCompleted() && l.getSessionDate() != null && !l.getSessionDate().isBefore(today.minusDays(29)) && !l.getSessionDate().isAfter(today)).mapToInt(LearningSession::getDurationMinutes).sum();
        List<JobApplication> apps = applicationRepository.findByUserId(user.id());
        List<GithubRepo> repos = List.of();
        String githubError = null;
        String username = preferenceService.getOrCreate(user.id()).getGithubUsername();
        if (username != null && !username.isBlank()) {
            try {
                repos = githubService.repos(username);
            } catch (Exception e) {
                githubError = "Unable to load GitHub repositories for @" + username;
            }
        }
        return new CareerOverview(
                (int) goalRepository.findByUserId(user.id()).stream().filter(g -> "ACTIVE".equals(g.getStatus())).count(),
                skills.size(), avgLevel,
                (int) projectRepository.findByUserId(user.id()).stream().filter(p -> "IN_PROGRESS".equals(p.getStatus())).count(),
                (int) projectRepository.findByUserId(user.id()).stream().filter(p -> "COMPLETED".equals(p.getStatus())).count(),
                apps.size(),
                (int) apps.stream().filter(a -> "INTERVIEW".equals(a.getStatus())).count(),
                (int) apps.stream().filter(a -> "OFFER".equals(a.getStatus())).count(),
                (int) certificationRepository.findByUserId(user.id()).stream().filter(c -> "EARNED".equals(c.getStatus())).count(),
                min7, min30, repos, githubError);
    }

    @GetMapping("/github")
    public Map<String, Object> github(@RequestParam(required = false) String username, @AuthenticationPrincipal AuthUser user) {
        String name = username != null && !username.isBlank() ? username.trim() : preferenceService.getOrCreate(user.id()).getGithubUsername();
        if (name == null || name.isBlank()) throw ApiException.badRequest("Provide a GitHub username in Settings or as a query parameter");
        List<GithubRepo> repos = githubService.repos(name);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("username", name);
        out.put("repos", repos);
        return out;
    }
}

@Service
class GithubService {
    private final RestClient restClient = RestClient.builder()
            .baseUrl("https://api.github.com")
            .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
            .defaultHeader(HttpHeaders.USER_AGENT, "LIFORA-Personal-Life-OS")
            .build();

    @SuppressWarnings("unchecked")
    public List<CareerOverviewController.GithubRepo> repos(String username) {
        if (!username.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?")) {
            throw ApiException.badRequest("Invalid GitHub username");
        }
        try {
            List<Map<String, Object>> response = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/users/{username}/repos").queryParam("per_page", 30).queryParam("sort", "updated").build(username))
                    .retrieve().body(List.class);
            if (response == null) return List.of();
            List<CareerOverviewController.GithubRepo> repos = new ArrayList<>();
            for (Map<String, Object> r : response) {
                repos.add(new CareerOverviewController.GithubRepo(
                        str(r.get("name")), str(r.get("description")), str(r.get("html_url")), str(r.get("language")),
                        num(r.get("stargazers_count")), num(r.get("forks_count")), str(r.get("updated_at")),
                        Boolean.TRUE.equals(r.get("fork"))));
            }
            return repos;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("GitHub user not found or GitHub API unavailable");
        }
    }

    private String str(Object o) { return o == null ? null : String.valueOf(o); }
    private int num(Object o) { return o instanceof Number n ? n.intValue() : 0; }
}
