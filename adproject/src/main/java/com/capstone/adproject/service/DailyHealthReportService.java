package com.capstone.adproject.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.capstone.adproject.dto.ai.AiUsageReport;
import com.capstone.adproject.model.DailyReportSettings;
import com.capstone.adproject.repositories.DailyReportSettingsRepository;
import com.capstone.adproject.service.MonitoringService.Check;
import com.capstone.adproject.service.MonitoringService.ErrorEvent;
import com.capstone.adproject.service.MonitoringService.Snapshot;

/**
 * Sends a daily Telegram summary at 09:00 Malaysia time (Asia/Kuala_Lumpur) covering
 * server health, resource utilization, errors, application activity, upcoming deadlines,
 * and AI/DeepSeek balance status.
 */
@Service
public class DailyHealthReportService {

    private static final Logger log = LoggerFactory.getLogger(DailyHealthReportService.class);
    private static final int TELEGRAM_SAFE_LIMIT = 3900;
    private static final DateTimeFormatter MYT_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");
    private static final Set<String> VALID_FREQUENCIES = Set.of("DAILY", "EVERY_12_HOURS", "EVERY_6_HOURS", "WEEKLY");

    private final MonitoringService monitoringService;
    private final AlertingService alertingService;
    private final AiUsageService aiUsageService;
    private final AiServiceClient aiServiceClient;
    private final AiUsageSettingsService aiUsageSettingsService;
    private final DailyReportSettingsRepository settingsRepository;
    private final JdbcTemplate jdbcTemplate;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DesktopInstallerService desktopInstallerService;

    @Value("${app.daily-report.enabled:true}")
    private boolean defaultEnabled;

    @Value("${app.daily-report.zone:Asia/Kuala_Lumpur}")
    private String defaultZone;

    @Value("${adproject.environment-label:production}")
    private String environmentLabel;

    public DailyHealthReportService(
            MonitoringService monitoringService,
            AlertingService alertingService,
            AiUsageService aiUsageService,
            AiServiceClient aiServiceClient,
            AiUsageSettingsService aiUsageSettingsService,
            DailyReportSettingsRepository settingsRepository,
            JdbcTemplate jdbcTemplate) {
        this.monitoringService = monitoringService;
        this.alertingService = alertingService;
        this.aiUsageService = aiUsageService;
        this.aiServiceClient = aiServiceClient;
        this.aiUsageSettingsService = aiUsageSettingsService;
        this.settingsRepository = settingsRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public DailyReportSettings getSettings() {
        return settingsRepository.findById(DailyReportSettings.SINGLETON_ID)
                .orElseGet(() -> {
                    DailyReportSettings s = new DailyReportSettings();
                    s.setId(DailyReportSettings.SINGLETON_ID);
                    s.setEnabled(defaultEnabled);
                    s.setFrequency("DAILY");
                    s.setSendTime("09:00");
                    s.setDayOfWeek("MONDAY");
                    s.setTimezone(defaultZone != null && !defaultZone.isBlank() ? defaultZone : "Asia/Kuala_Lumpur");
                    return s;
                });
    }

    public DailyReportSettings saveSettings(boolean enabled, String frequency, String sendTime,
                                            String dayOfWeek, String timezone, String updatedBy) {
        DailyReportSettings s = getSettings();
        s.setEnabled(enabled);
        String freq = frequency != null ? frequency.trim().toUpperCase(Locale.ROOT) : "DAILY";
        s.setFrequency(VALID_FREQUENCIES.contains(freq) ? freq : "DAILY");
        LocalTime parsedTime = parseTimeOrDefault(sendTime);
        s.setSendTime(String.format(Locale.ROOT, "%02d:%02d", parsedTime.getHour(), parsedTime.getMinute()));
        try {
            DayOfWeek dow = DayOfWeek.valueOf(dayOfWeek != null ? dayOfWeek.trim().toUpperCase(Locale.ROOT) : "MONDAY");
            s.setDayOfWeek(dow.name());
        } catch (IllegalArgumentException e) {
            s.setDayOfWeek("MONDAY");
        }
        String tz = timezone != null && !timezone.isBlank() ? timezone.trim() : "Asia/Kuala_Lumpur";
        try {
            ZoneId.of(tz);
            s.setTimezone(tz);
        } catch (Exception e) {
            s.setTimezone("Asia/Kuala_Lumpur");
        }
        s.setUpdatedBy(updatedBy);
        s.setUpdatedAt(LocalDateTime.now());
        return settingsRepository.save(s);
    }

    @Scheduled(fixedRate = 60000, initialDelay = 60000)
    public void checkScheduleAndSend() {
        DailyReportSettings cfg = getSettings();
        if (!cfg.isEnabled() || !alertingService.isTelegramConfigured()) {
            return;
        }
        ZoneId zone = safeZone(cfg.getTimezone());
        ZonedDateTime now = ZonedDateTime.now(zone);
        if (!isDueNow(cfg, now)) {
            return;
        }
        boolean sent = sendNow();
        if (sent) {
            cfg.setLastSentAt(now.toLocalDateTime());
            settingsRepository.save(cfg);
        }
    }

    public boolean sendNow() {
        if (!alertingService.isTelegramConfigured()) {
            log.info("Summary report skipped: Telegram is not configured.");
            return false;
        }
        try {
            String message = buildDailyReport();
            boolean sent = alertingService.sendTelegram(message);
            if (sent) {
                log.info("Server & application summary sent to Telegram.");
            } else {
                log.warn("Server & application summary failed to send via Telegram.");
            }
            return sent;
        } catch (Exception e) {
            log.warn("Failed to build/send summary report: {}", e.getMessage());
            return false;
        }
    }

    boolean isDueNow(DailyReportSettings cfg, ZonedDateTime now) {
        LocalTime target = parseTimeOrDefault(cfg.getSendTime());
        if (now.getMinute() != target.getMinute()) {
            return false;
        }
        String freq = cfg.getFrequency() != null ? cfg.getFrequency() : "DAILY";
        boolean hourMatches = switch (freq) {
            case "EVERY_6_HOURS" -> Math.floorMod(now.getHour() - target.getHour(), 6) == 0;
            case "EVERY_12_HOURS" -> Math.floorMod(now.getHour() - target.getHour(), 12) == 0;
            case "WEEKLY" -> {
                String expectedDay = cfg.getDayOfWeek() != null ? cfg.getDayOfWeek() : "MONDAY";
                yield now.getDayOfWeek().name().equalsIgnoreCase(expectedDay) && now.getHour() == target.getHour();
            }
            default -> now.getHour() == target.getHour();
        };
        if (!hourMatches) {
            return false;
        }
        if (cfg.getLastSentAt() != null) {
            long minsSinceLast = ChronoUnit.MINUTES.between(cfg.getLastSentAt(), now.toLocalDateTime());
            if (minsSinceLast >= 0 && minsSinceLast < 55) {
                return false;
            }
        }
        return true;
    }

    private LocalTime parseTimeOrDefault(String raw) {
        if (raw == null || raw.isBlank()) return LocalTime.of(9, 0);
        try {
            return LocalTime.parse(raw.trim());
        } catch (Exception e) {
            return LocalTime.of(9, 0);
        }
    }

    private ZoneId safeZone(String raw) {
        try {
            return ZoneId.of(raw != null && !raw.isBlank() ? raw.trim() : "Asia/Kuala_Lumpur");
        } catch (Exception e) {
            return ZoneId.of("Asia/Kuala_Lumpur");
        }
    }

    private static String statusMark(MonitoringService.Level level) {
        return level == MonitoringService.Level.UP ? "✅" : "❌";
    }

    public String buildDailyReport() {
        DailyReportSettings cfg = getSettings();
        ZoneId zone = safeZone(cfg.getTimezone());
        String timestamp = ZonedDateTime.now(zone).format(MYT_FMT) + " (" + zone.getId() + ")";
        Snapshot snap = monitoringService.snapshot();

        StringBuilder sb = new StringBuilder();
        sb.append("IAMS DAILY SUMMARY REPORT\n");
        sb.append("Environment: ").append(environmentLabel).append("\n");
        sb.append("Generated: ").append(timestamp).append("\n");
        sb.append("----------------------------------------\n\n");

        // 1. Server & Infrastructure
        sb.append("1. SERVER & INFRASTRUCTURE\n");
        sb.append("- Overall Status: ").append(statusMark(snap.overall())).append(" ").append(snap.overall()).append("\n");
        sb.append("- Uptime: ").append(snap.uptimeText()).append(" | Build: ").append(snap.revision())
                .append(" | Java ").append(snap.javaVersion()).append("\n");
        sb.append("- Memory (Heap): ").append(snap.heapUsedMb()).append(" / ").append(snap.heapMaxMb())
                .append(" MB (").append(snap.heapPercent()).append("%)\n");
        double diskUsedGb = Math.max(0, snap.diskTotalMb() - snap.diskFreeMb()) / 1024.0;
        double diskTotalGb = snap.diskTotalMb() / 1024.0;
        double diskFreeGb = snap.diskFreeMb() / 1024.0;
        sb.append(String.format(Locale.ROOT,
                "- Disk Usage: %.1f / %.1f GB (%d%% used, %.1f GB free)\n",
                diskUsedGb, diskTotalGb, snap.diskUsedPercent(), diskFreeGb));
        double loadPct = snap.processors() > 0 && snap.loadAverage() >= 0
                ? (snap.loadAverage() * 100.0 / snap.processors())
                : -1.0;
        sb.append(String.format(Locale.ROOT,
                "- CPU Load: %s (%d cores) | Threads: %d\n",
                loadPct >= 0 ? String.format(Locale.ROOT, "%.2f (%.0f%%)", snap.loadAverage(), loadPct) : "n/a",
                snap.processors(), snap.threads()));
        sb.append("- Component Checks:\n");
        for (Check check : snap.checks()) {
            sb.append("  * ").append(statusMark(check.level())).append(" ")
                    .append(check.name()).append(": ").append(check.level());
            if (check.latencyMs() != null) {
                sb.append(" (").append(check.latencyMs()).append(" ms)");
            }
            if (check.level() != MonitoringService.Level.UP && check.detail() != null && !check.detail().isBlank()) {
                sb.append(" - ").append(check.detail());
            }
            sb.append("\n");
        }

        // 2. Errors & Reliability
        Instant cutoff24h = Instant.now().minus(24, ChronoUnit.HOURS);
        List<ErrorEvent> recent24h = snap.recentErrors().stream()
                .filter(e -> e.at() != null && e.at().isAfter(cutoff24h))
                .toList();
        sb.append("\n2. ERRORS & RELIABILITY\n");
        sb.append("- 5xx Server Errors: ").append(snap.serverErrors()).append("\n");
        sb.append("- 4xx Client Errors: ").append(snap.clientErrors()).append("\n");
        sb.append("- Schema Incidents: ").append(snap.schemaIncidents()).append("\n");
        sb.append("- Errors in Last 24h: ").append(recent24h.size()).append("\n");
        if (recent24h.isEmpty()) {
            sb.append("  * ✅ No server errors recorded in the last 24h.\n");
        } else {
            int shown = Math.min(5, recent24h.size());
            for (int i = 0; i < shown; i++) {
                ErrorEvent e = recent24h.get(i);
                sb.append("  * ❌ [").append(e.status()).append("] ")
                        .append(e.method()).append(" ").append(e.path())
                        .append(" - ").append(e.exceptionShort()).append("\n");
            }
        }

        // 3. Application Metrics
        sb.append("\n3. APPLICATION METRICS\n");
        long courses = queryLong("SELECT COUNT(*) FROM courses");
        long assessments = queryLong("SELECT COUNT(*) FROM assessment");
        long groups = queryLong("SELECT COUNT(*) FROM project_group");
        long students = queryLong("SELECT COUNT(*) FROM student");
        long assessors = queryLong("SELECT COUNT(*) FROM lecturer");
        long pendingStudentWelcome = queryLong("SELECT COUNT(*) FROM student WHERE welcome_email_sent_at IS NULL");
        long pendingAssessorWelcome = queryLong("SELECT COUNT(*) FROM lecturer WHERE welcome_email_sent_at IS NULL");
        long totalSubmissions = queryLong("SELECT COUNT(*) FROM assessment_submissions");
        long submissions24h = queryLong("SELECT COUNT(*) FROM assessment_submissions WHERE submitted_at >= NOW() - INTERVAL 24 HOUR");
        long submissionBytes = queryLong("SELECT COALESCE(SUM(file_size_bytes), 0) FROM assessment_submissions");
        long totalMarks = queryLong("SELECT COUNT(*) FROM marks");
        long totalComments = queryLong("SELECT COUNT(*) FROM assessment_comments");
        long pendingComments = queryLong("SELECT COUNT(*) FROM assessment_comments WHERE approval_status = 'PENDING'");
        long upcomingDeadlines = queryLong("SELECT COUNT(*) FROM deadlines WHERE date BETWEEN NOW() AND NOW() + INTERVAL 72 HOUR");
        long upcomingSubDeadlines = queryLong("SELECT COUNT(*) FROM assessment WHERE submission_deadline BETWEEN NOW() AND NOW() + INTERVAL 72 HOUR");

        sb.append("- Courses: ").append(courses)
                .append(" | Assessments: ").append(assessments)
                .append(" | Groups: ").append(groups).append("\n");
        sb.append("- Users: ").append(students).append(" students, ").append(assessors).append(" assessors\n");
        if (pendingStudentWelcome > 0 || pendingAssessorWelcome > 0) {
            sb.append("- Unsent Welcome Emails: ❌ ").append(pendingStudentWelcome)
                    .append(" students, ").append(pendingAssessorWelcome).append(" assessors\n");
        } else {
            sb.append("- Unsent Welcome Emails: ✅ 0\n");
        }
        sb.append(String.format(Locale.ROOT,
                "- Report Submissions: +%d (last 24h) | %d total (%.1f MB stored)\n",
                submissions24h, totalSubmissions, submissionBytes / 1048576.0));
        sb.append("- Evaluations: ").append(totalMarks).append(" marks | ")
                .append(totalComments).append(" comments (").append(pendingComments).append(" pending)\n");
        sb.append("- Upcoming Deadlines (72h): ").append(upcomingDeadlines)
                .append(" marking, ").append(upcomingSubDeadlines).append(" report submission\n");

        // 4. AI Service & Balance
        sb.append("\n4. AI SERVICE & BALANCE\n");
        try {
            AiUsageReport usage = aiUsageService.report(1);
            AiUsageReport.Totals period = usage.period();
            BigDecimal mtdSpend = usage.monthToDate().costUsd();
            BigDecimal budget = aiUsageSettingsService.monthlyBudgetUsd();
            sb.append("- Last 24h: ").append(period.requests()).append(" requests | ")
                    .append(period.cacheHits()).append(" cache hits | ")
                    .append(period.failedCalls()).append(" failed calls\n");
            sb.append("- MTD Spend: $").append(mtdSpend != null ? mtdSpend.toPlainString() : "0.00");
            if (budget != null && budget.compareTo(BigDecimal.ZERO) > 0) {
                sb.append(" / $").append(budget.toPlainString()).append(" budget");
            }
            sb.append("\n");
        } catch (Exception e) {
            sb.append("- AI Usage: ❌ unavailable\n");
        }

        try {
            AiServiceClient.Balance balance = aiServiceClient.providerBalance();
            if (balance != null && balance.supported()) {
                BigDecimal lowThreshold = aiUsageSettingsService.lowBalanceAlert();
                if (balance.balances() != null && !balance.balances().isEmpty()) {
                    AiServiceClient.Amount primary = AiBudgetWatcher.selectPrimaryBalance(balance.balances());
                    if (primary != null) {
                        double total = primary.total() != null ? primary.total() : 0.0;
                        boolean low = Boolean.FALSE.equals(balance.available())
                                || total <= 0.0
                                || (lowThreshold != null && total < lowThreshold.doubleValue());
                        sb.append(String.format(Locale.ROOT,
                                "- %s Balance: %s %.2f %s%s\n",
                                balance.provider(),
                                low ? "❌" : "✅",
                                total, primary.currency(),
                                low ? " (INSUFFICIENT / LOW - top up required)" : " (OK)"));
                    }
                } else if (balance.error() != null) {
                    sb.append("- ").append(balance.provider()).append(" Balance: ❌ check failed (")
                            .append(balance.error()).append(")\n");
                }
            }
        } catch (Exception e) {
            sb.append("- Provider Balance: ❌ unavailable\n");
        }

        // 5. Desktop App Installers
        if (desktopInstallerService != null) {
            sb.append("\n5. DESKTOP APP INSTALLERS\n");
            var installers = desktopInstallerService.statusMap();
            for (var entry : installers.entrySet()) {
                var info = entry.getValue();
                String label = switch (entry.getKey()) {
                    case "mac" -> "macOS (.dmg)";
                    case "win" -> "Windows (.exe)";
                    default -> "Linux (.AppImage)";
                };
                if (info.available()) {
                    sb.append("- ").append(label).append(": ✅ Ready (").append(info.sizeMbText()).append(")\n");
                } else {
                    sb.append("- ").append(label).append(": ❌ Not uploaded\n");
                }
            }
        }

        String text = sb.toString().trim();
        if (text.length() > TELEGRAM_SAFE_LIMIT) {
            return text.substring(0, TELEGRAM_SAFE_LIMIT - 20) + "\n...(truncated)";
        }
        return text;
    }

    private long queryLong(String sql) {
        try {
            Long value = jdbcTemplate.queryForObject(sql, Long.class);
            return value != null ? value : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }
}
