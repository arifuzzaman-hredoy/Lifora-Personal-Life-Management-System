package com.lifora.api.search;

import com.lifora.api.academic.*;
import com.lifora.api.calendar.CalendarEventRepository;
import com.lifora.api.english.Book;
import com.lifora.api.english.BookRepository;
import com.lifora.api.english.Vocabulary;
import com.lifora.api.english.VocabularyRepository;
import com.lifora.api.goal.Goal;
import com.lifora.api.goal.GoalRepository;
import com.lifora.api.habit.Habit;
import com.lifora.api.habit.HabitRepository;
import com.lifora.api.personal.Achievement;
import com.lifora.api.personal.AchievementRepository;
import com.lifora.api.personal.JournalEntry;
import com.lifora.api.personal.JournalEntryRepository;
import com.lifora.api.routine.Activity;
import com.lifora.api.routine.ActivityRepository;
import com.lifora.api.security.AuthUser;
import com.lifora.api.social.SocialCommitment;
import com.lifora.api.social.SocialCommitmentRepository;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
public class SearchController {
    private final TaskRepository taskRepository;
    private final HabitRepository habitRepository;
    private final GoalRepository goalRepository;
    private final ActivityRepository activityRepository;
    private final AcademicSubjectRepository subjectRepository;
    private final AcademicChapterRepository chapterRepository;
    private final BookRepository bookRepository;
    private final VocabularyRepository vocabularyRepository;
    private final JournalEntryRepository journalRepository;
    private final SocialCommitmentRepository socialRepository;
    private final AchievementRepository achievementRepository;
    private final CalendarEventRepository eventRepository;

    public record Item(Long id, String title, String subtitle, String url, String meta) {}
    public record Group(String type, String label, List<Item> items) {}

    @GetMapping
    public Map<String, Object> search(@RequestParam("q") String query, @AuthenticationPrincipal AuthUser user) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("query", query == null ? "" : query.trim());
        if (q.length() < 2) {
            out.put("groups", List.of());
            out.put("total", 0);
            out.put("hint", "Type at least 2 characters to search.");
            return out;
        }
        Long uid = user.id();
        List<Group> groups = new ArrayList<>();
        int[] total = {0};

        addGroup(groups, "tasks", "Tasks", taskRepository.findByUserId(uid).stream()
                .filter(t -> contains(t.getTitle(), q) || contains(t.getDescription(), q) || contains(t.getCategory(), q))
                .sorted((a, b) -> Long.compare(b.getId() == null ? 0 : b.getId(), a.getId() == null ? 0 : a.getId()))
                .map(t -> new Item(t.getId(), t.getTitle(), join(" · ", t.getStatus(), t.getPriority(), t.getCategory()),
                        "/tasks?highlight=" + t.getId(), t.getDueDate() != null ? "Due " + t.getDueDate() : null)), 6, total);

        addGroup(groups, "habits", "Habits", habitRepository.findByUserId(uid).stream()
                .filter(h -> contains(h.getName(), q) || contains(h.getCategory(), q) || contains(h.getDescription(), q))
                .map(h -> new Item(h.getId(), h.getName(), join(" · ", h.getFrequency(), h.getCategory()), "/habits?highlight=" + h.getId(), null)), 5, total);

        addGroup(groups, "goals", "Goals", goalRepository.findByUserId(uid).stream()
                .filter(g -> contains(g.getTitle(), q) || contains(g.getDescription(), q) || contains(g.getCategory(), q))
                .map(g -> new Item(g.getId(), g.getTitle(), join(" · ", g.getStatus(), g.getCategory()), "/personal-development?highlightGoal=" + g.getId(),
                        g.getTargetDate() != null ? "Target " + g.getTargetDate() : null)), 5, total);

        addGroup(groups, "activities", "Routine activities", activityRepository.findByUserId(uid).stream()
                .filter(a -> contains(a.getTitle(), q) || contains(a.getCategory(), q) || contains(a.getDescription(), q))
                .map(a -> new Item(a.getId(), a.getTitle(), join(" · ", a.getStartTime() != null ? a.getStartTime().toString() : null, a.getCategory(), a.isActive() ? null : "inactive"),
                        "/routine?highlight=" + a.getId(), null)), 5, total);

        addGroup(groups, "subjects", "Subjects", subjectRepository.findByUserId(uid).stream()
                .filter(s -> contains(s.getName(), q) || contains(s.getCode(), q) || contains(s.getInstitution(), q))
                .map(s -> new Item(s.getId(), s.getName(), join(" · ", s.getCode(), s.getInstitution(), s.getSemester()), "/academics?highlightSubject=" + s.getId(), null)), 5, total);

        addGroup(groups, "chapters", "Chapters", chapterRepository.findByUserId(uid).stream()
                .filter(c -> contains(c.getTitle(), q) || contains(c.getNotes(), q))
                .map(c -> new Item(c.getId(), c.getTitle(), join(" · ", c.getStatus(), c.getDifficulty()), "/academics?highlightChapter=" + c.getId(), null)), 5, total);

        addGroup(groups, "books", "Books", bookRepository.findByUserId(uid).stream()
                .filter(b -> contains(b.getTitle(), q) || contains(b.getAuthor(), q) || contains(b.getCategory(), q))
                .map(b -> new Item(b.getId(), b.getTitle(), join(" · ", b.getAuthor(), b.getStatus()), "/english?highlightBook=" + b.getId(), null)), 5, total);

        addGroup(groups, "vocabulary", "Vocabulary", vocabularyRepository.findByUserId(uid).stream()
                .filter(v -> contains(v.getWord(), q) || contains(v.getMeaning(), q))
                .map(v -> new Item(v.getId(), v.getWord(), v.getMeaning(), "/english?highlightWord=" + v.getId(), null)), 5, total);

        addGroup(groups, "journal", "Journal entries", journalRepository.findByUserId(uid).stream()
                .filter(j -> contains(j.getTitle(), q) || contains(j.getContent(), q) || contains(j.getGratitude(), q))
                .sorted((a, b) -> b.getEntryDate().compareTo(a.getEntryDate()))
                .map(j -> new Item(j.getId(), j.getTitle() != null && !j.getTitle().isBlank() ? j.getTitle() : "Journal · " + j.getEntryDate(),
                        truncate(j.getContent(), 110), "/personal-development?highlightJournal=" + j.getId(), String.valueOf(j.getEntryDate()))), 5, total);

        addGroup(groups, "social", "Social commitments", socialRepository.findByUserId(uid).stream()
                .filter(s -> contains(s.getTitle(), q) || contains(s.getPersonName(), q) || contains(s.getNotes(), q))
                .map(s -> new Item(s.getId(), s.getTitle(), join(" · ", s.getPersonName(), s.getType(), s.getRelationship()), "/social?highlight=" + s.getId(),
                        s.getEventDate() != null ? String.valueOf(s.getEventDate()) : null)), 5, total);

        addGroup(groups, "events", "Calendar events", eventRepository.findByUserId(uid).stream()
                .filter(e -> contains(e.getTitle(), q) || contains(e.getDescription(), q) || contains(e.getLocation(), q))
                .map(e -> new Item(e.getId(), e.getTitle(), join(" · ", e.getEventType(), e.getLocation()), "/calendar?highlightEvent=" + e.getId(),
                        e.getStartAt() != null ? e.getStartAt().toString().substring(0, 10) : null)), 5, total);

        addGroup(groups, "achievements", "Achievements", achievementRepository.findByUserId(uid).stream()
                .filter(a -> contains(a.getTitle(), q) || contains(a.getDescription(), q))
                .map(a -> new Item(a.getId(), a.getTitle(), truncate(a.getDescription(), 100), "/personal-development?highlightAchievement=" + a.getId(),
                        a.getAchievementDate() != null ? String.valueOf(a.getAchievementDate()) : null)), 5, total);

        out.put("groups", groups);
        out.put("total", total[0]);
        return out;
    }

    private <T> void addGroup(List<Group> groups, String type, String label, java.util.stream.Stream<Item> stream, int limit, int[] total) {
        List<Item> items = stream.limit(limit).toList();
        if (!items.isEmpty()) {
            groups.add(new Group(type, label, items));
            total[0] += items.size();
        }
    }

    private boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }

    private String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isBlank()) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(p);
        }
        return sb.toString();
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        String clean = s.replaceAll("\\s+", " ").trim();
        return clean.length() <= max ? clean : clean.substring(0, max - 1) + "…";
    }
}
