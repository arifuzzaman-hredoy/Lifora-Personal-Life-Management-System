package com.lifora.api.english;

import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/english")
@RequiredArgsConstructor
public class EnglishOverviewController {
    private final VocabularyRepository vocabularyRepository;
    private final PracticeSessionRepository practiceRepository;
    private final BookRepository bookRepository;
    private final ReadingLogRepository readingLogRepository;
    private final PreferenceService preferenceService;

    public record EnglishOverview(int vocabTotal, int vocabMastered, int vocabDueToday, int practiceMinutes30d,
                                  Map<String, Integer> practiceMinutesByType, int booksReading, int booksCompleted,
                                  int booksToRead, int pagesThisMonth, int readingMinutesToday, int readingMinutesThisMonth,
                                  int readingGoalMinutesPerDay, int readingGoalBooksPerMonth, int booksCompletedThisMonth) {}

    @GetMapping("/overview")
    public EnglishOverview overview(@AuthenticationPrincipal AuthUser user) {
        UserPreference pref = preferenceService.getOrCreate(user.id());
        ZoneId zone;
        try { zone = ZoneId.of(pref.getTimezone()); } catch (Exception e) { zone = ZoneId.of("Asia/Dhaka"); }
        LocalDate today = LocalDate.now(zone);
        YearMonth month = YearMonth.from(today);

        List<Vocabulary> vocab = vocabularyRepository.findByUserId(user.id());
        int mastered = (int) vocab.stream().filter(v -> v.getMasteryLevel() != null && v.getMasteryLevel() >= 4).count();
        int due = (int) vocab.stream().filter(v -> v.getReviewDate() != null && !v.getReviewDate().isAfter(today)).count();

        List<PracticeSession> practices = practiceRepository.findByUserId(user.id());
        int practice30 = practices.stream().filter(p -> p.isCompleted() && p.getSessionDate() != null
                && !p.getSessionDate().isBefore(today.minusDays(29)) && !p.getSessionDate().isAfter(today)).mapToInt(PracticeSession::getDurationMinutes).sum();
        Map<String, Integer> byType = new LinkedHashMap<>();
        for (String type : List.of("SPEAKING", "LISTENING", "GRAMMAR", "WRITING")) byType.put(type, 0);
        practices.stream().filter(p -> p.isCompleted() && p.getSessionDate() != null
                        && !p.getSessionDate().isBefore(today.minusDays(29)) && !p.getSessionDate().isAfter(today))
                .collect(Collectors.groupingBy(p -> p.getPracticeType() == null ? "OTHER" : p.getPracticeType(),
                        Collectors.summingInt(PracticeSession::getDurationMinutes)))
                .forEach(byType::put);

        List<Book> books = bookRepository.findByUserId(user.id());
        int reading = (int) books.stream().filter(b -> "READING".equals(b.getStatus())).count();
        int completed = (int) books.stream().filter(b -> "COMPLETED".equals(b.getStatus())).count();
        int toRead = (int) books.stream().filter(b -> "TO_READ".equals(b.getStatus())).count();
        int completedThisMonth = (int) books.stream().filter(b -> "COMPLETED".equals(b.getStatus()) && b.getCompletedAt() != null
                && YearMonth.from(b.getCompletedAt()).equals(month)).count();

        List<ReadingLog> logs = readingLogRepository.findByUserId(user.id());
        int pagesThisMonth = logs.stream().filter(l -> l.getLogDate() != null && YearMonth.from(l.getLogDate()).equals(month)).mapToInt(ReadingLog::getPagesRead).sum();
        int minutesToday = logs.stream().filter(l -> today.equals(l.getLogDate())).mapToInt(ReadingLog::getMinutes).sum();
        int minutesMonth = logs.stream().filter(l -> l.getLogDate() != null && YearMonth.from(l.getLogDate()).equals(month)).mapToInt(ReadingLog::getMinutes).sum();

        return new EnglishOverview(vocab.size(), mastered, due, practice30, byType, reading, completed, toRead,
                pagesThisMonth, minutesToday, minutesMonth, pref.getReadingGoalMinutesPerDay(), pref.getReadingGoalBooksPerMonth(), completedThisMonth);
    }
}
