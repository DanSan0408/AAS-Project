package com.capstone.adproject.controller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.propertyeditors.CustomDateEditor;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import com.capstone.adproject.model.SubmissionAnnotation;
import com.capstone.adproject.service.AssessmentSubmissionService;
import com.capstone.adproject.util.HtmlSanitizerUtil;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.capstone.adproject.dto.AssessmentAssignmentDto;
import com.capstone.adproject.dto.GroupAssignmentDto;
import com.capstone.adproject.dto.RandomizationInputDto;
import com.capstone.adproject.model.Assessment;
import com.capstone.adproject.model.AssessmentComment;
import com.capstone.adproject.model.Course;
import com.capstone.adproject.model.Deadline;
import com.capstone.adproject.model.Group;
import com.capstone.adproject.model.Lecturer;
import com.capstone.adproject.model.LecturerGroupAssignment;
import com.capstone.adproject.model.LecturerRubricAssignment;
import com.capstone.adproject.model.LecturerStudentAssignment;
import com.capstone.adproject.model.Rubric;
import com.capstone.adproject.model.Student;
import com.capstone.adproject.model.StudentAssessmentAssignment;
import com.capstone.adproject.repositories.GroupRepository;
import com.capstone.adproject.repositories.LecturerGroupAssignmentRepository;
import com.capstone.adproject.repositories.LecturerRepository;
import com.capstone.adproject.repositories.LecturerRubricAssignmentRepository;
import com.capstone.adproject.repositories.LecturerStudentAssignmentRepository;
import com.capstone.adproject.repositories.StudentAssessmentAssignmentRepository;
import com.capstone.adproject.service.AdminService;
import com.capstone.adproject.service.AssessmentService;
import com.capstone.adproject.service.CourseScopeService;
import com.capstone.adproject.service.CustomUserDetailsService;
import com.capstone.adproject.service.DeadlineService;
import com.capstone.adproject.service.EmailService;
import com.capstone.adproject.service.ProgressTrackingService;
import com.capstone.adproject.service.RubricService;
import com.capstone.adproject.service.SuperAdminService;
import com.capstone.adproject.service.AssessmentCommentService;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final CustomUserDetailsService userDetailsService;
    private final AdminService adminService;
    private final AssessmentService assessmentService;
    private final DeadlineService deadlineService;
    private final RubricService rubricService;
    private final SuperAdminService superAdminService;
    private final CourseScopeService courseScopeService;
    private final GroupRepository groupRepository;
    private final LecturerRepository lecturerRepository;
    private final LecturerGroupAssignmentRepository assignmentRepository;
    private final LecturerStudentAssignmentRepository studentAssignmentRepository;
    private final LecturerRubricAssignmentRepository rubricAssignmentRepository;
    private final StudentAssessmentAssignmentRepository studentAssessmentAssignmentRepository;
    private final ProgressTrackingService progressTrackingService;
    private final EmailService emailService;
    private final AssessmentCommentService assessmentCommentService;
    private final AssessmentSubmissionService assessmentSubmissionService;

    // constructor
    public AdminController(
            AdminService adminService,
            AssessmentService assessmentService,
            DeadlineService deadlineService,
            RubricService rubricService,
            SuperAdminService superAdminService,
            CourseScopeService courseScopeService,
            GroupRepository groupRepository,
            LecturerRepository lecturerRepository,
            LecturerGroupAssignmentRepository assignmentRepository,
            LecturerStudentAssignmentRepository studentAssignmentRepository,
            LecturerRubricAssignmentRepository rubricAssignmentRepository,
            StudentAssessmentAssignmentRepository studentAssessmentAssignmentRepository,
            ProgressTrackingService progressTrackingService,
            CustomUserDetailsService userDetailsService,
            EmailService emailService,
            AssessmentCommentService assessmentCommentService,
            AssessmentSubmissionService assessmentSubmissionService) {
        this.adminService = adminService;
        this.assessmentService = assessmentService;
        this.deadlineService = deadlineService;
        this.rubricService = rubricService;
        this.superAdminService = superAdminService;
        this.courseScopeService = courseScopeService;
        this.groupRepository = groupRepository;
        this.lecturerRepository = lecturerRepository;
        this.assignmentRepository = assignmentRepository;
        this.studentAssignmentRepository = studentAssignmentRepository;
        this.rubricAssignmentRepository = rubricAssignmentRepository;
        this.studentAssessmentAssignmentRepository = studentAssessmentAssignmentRepository;
        this.progressTrackingService = progressTrackingService;
        this.userDetailsService = userDetailsService;
        this.emailService = emailService;
        this.assessmentCommentService = assessmentCommentService;
        this.assessmentSubmissionService = assessmentSubmissionService;
    }

    // ensure that dates objects are converted as dates
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");
        dateFormat.setLenient(false);
        binder.registerCustomEditor(Date.class, new CustomDateEditor(dateFormat, true));
    }

    // extract the identitiy of the currently logged in user from spring security
    private String getLoggedInUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            return authentication.getName();
        }
        return "Admin";
    }

    private List<Course> getManagedCoursesForCurrentAdmin() {
        return courseScopeService.getManagedCoursesForCurrentUser();
    }

    /** Course-level authority (edit, delete, invite): admin of the course, not merely an assessor or student in it. */
    private boolean isManagedCourseId(Long courseId) {
        return courseScopeService.isAdminOfCourse(courseId);
    }

    private boolean isCourseCreatedByCurrentAdmin(Course course) {
        if (course == null || course.getId() == null) {
            return false;
        }

        // Legacy data fallback: older courses may not have createdBy set.
        if (course.getCreatedBy() == null) {
            return isManagedCourseId(course.getId());
        }

        String loggedInIdentity = getLoggedInUsername();
        if (loggedInIdentity == null || loggedInIdentity.isBlank()) {
            return false;
        }

        String normalizedIdentity = loggedInIdentity.trim().toLowerCase(Locale.ROOT);
        String createdByEmail = course.getCreatedBy().getEmail();
        String createdByUsername = course.getCreatedBy().getUsername();

        return (createdByEmail != null && createdByEmail.trim().toLowerCase(Locale.ROOT).equals(normalizedIdentity))
                || (createdByUsername != null
                        && createdByUsername.trim().toLowerCase(Locale.ROOT).equals(normalizedIdentity));
    }

    private boolean ownsStudent(Student student) {
        return adminService.isStudentInActiveCourse(student);
    }

    private boolean ownsLecturer(Lecturer lecturer) {
        if (lecturer == null) {
            return false;
        }
        if (lecturer.getCourse() != null && lecturer.getCourse().getId() != null
                && courseScopeService.isActiveCourseId(lecturer.getCourse().getId())) {
            return true;
        }
        return adminService.isLecturerInActiveCourse(lecturer);
    }

    private boolean ownsGroup(Group group) {
        return group != null
                && group.getCourse() != null
                && group.getCourse().getId() != null
                && courseScopeService.isActiveCourseId(group.getCourse().getId());
    }

    private boolean ownsAssessment(Assessment assessment) {
        return assessment != null
                && assessment.getCourse() != null
                && assessment.getCourse().getId() != null
                && courseScopeService.isActiveCourseId(assessment.getCourse().getId());
    }

    private boolean commentBelongsToAssessment(Long commentId, Long assessmentId) {
        if (commentId == null || assessmentId == null) {
            return false;
        }
        return assessmentCommentService.getCommentById(commentId)
                .map(comment -> comment.getAssessment() != null
                        && assessmentId.equals(comment.getAssessment().getId()))
                .orElse(false);
    }

    @PostMapping("/switch-course")
    public String switchCourse(
            @RequestParam(value = "courseId", required = false) Long courseId,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        if (courseId == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please select a valid course.");
            return resolvePostSwitchRedirect(request, "/admin/home");
        }
        boolean switched = courseScopeService.canActAsAdminInCourse(courseId)
                && courseScopeService.setActiveCourseIdForCurrentUser(courseId);
        if (!switched) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to switch to that course.");
            return "redirect:/admin/home";
        }

        HttpSession session = request.getSession(true);
        session.setAttribute(CourseScopeService.ACTIVE_COURSE_SESSION_KEY, courseId);

        redirectAttributes.addFlashAttribute("successMessage", "Active course switched successfully.");

        return resolvePostSwitchRedirect(request, "/admin/home");
    }

    private String resolvePostSwitchRedirect(HttpServletRequest request, String fallbackPath) {
        String referer = request.getHeader("Referer");
        if (referer == null || referer.isBlank()) {
            return "redirect:" + fallbackPath;
        }
        try {
            java.net.URI uri = java.net.URI.create(referer.trim());
            String host = uri.getHost();
            if (host != null && !host.equalsIgnoreCase(request.getServerName())) {
                return "redirect:" + fallbackPath;
            }
            String path = uri.getRawPath();
            if (path == null || !path.startsWith("/") || path.startsWith("//")) {
                return "redirect:" + fallbackPath;
            }
            if (path.contains("/admin/switch-course")) {
                return "redirect:" + fallbackPath;
            }

            // Strip course-specific resource IDs so course switches never land on another course's record
            if (path.matches("^/rubrics/view/\\d+.*")
                    || path.matches("^/rubrics/edit/\\d+.*")
                    || path.matches("^/rubrics/assessment/edit/\\d+.*")
                    || path.matches("^/rubrics/edit-assessment/\\d+.*")) {
                return "redirect:/rubrics/manage";
            }
            if (path.matches("^/rubrics/templates/edit(?:-full)?/\\d+.*")) {
                return "redirect:/rubrics/templates";
            }
            if (path.matches("^/admin/progress-tracking/\\d+.*") || path.matches("^/admin/submissions/\\d+.*")) {
                return "redirect:/admin/progress-tracking";
            }
            if (path.matches("^/admin/data-views/assessment/\\d+.*")) {
                return "redirect:/admin/data-views";
            }
            if (path.matches("^/admin/edit-student/\\d+.*")) {
                return "redirect:/admin/manage-students";
            }
            if (path.matches("^/admin/edit-lecturer/\\d+.*")) {
                return "redirect:/admin/manage-lecturers";
            }
            if (path.matches("^/admin/group/edit/\\d+.*")) {
                return "redirect:/admin/group-assignment";
            }
            if (path.matches("^/admin/(?:lecturer|student)-assignments/\\d+.*")
                    || path.matches("^/admin/assessment/assign/\\d+.*")
                    || path.matches("^/admin/assessment/\\d+/submission-config(?:uration)?.*")
                    || path.matches("^/admin/comment-config/\\d+.*")) {
                return "redirect:/rubrics/manage";
            }
            if (path.matches("^/admin/courses/edit/\\d+.*")) {
                return "redirect:/admin/manage-courses";
            }
            if (path.matches("^/admin/comments/view/assessment/\\d+.*")) {
                return "redirect:/admin/progress-tracking?tab=comments";
            }
            if (path.matches("^/deadlines/edit/\\d+.*")) {
                return "redirect:/admin/home";
            }

            if (path.startsWith("/admin/data-views/overall")
                    || path.startsWith("/admin/data-views/factors")
                    || path.startsWith("/admin/data-views/edit-overrides")) {
                return "redirect:" + path;
            }

            String query = uri.getRawQuery();
            return "redirect:" + path + (query != null && !query.isBlank() ? "?" + query : "");
        } catch (Exception e) {
            return "redirect:" + fallbackPath;
        }
    }

    private String safeRedirect(HttpServletRequest request, String fallbackPath) {
        String referer = request.getHeader("Referer");
        if (referer == null || referer.isBlank()) {
            return "redirect:" + fallbackPath;
        }
        try {
            java.net.URI uri = java.net.URI.create(referer.trim());
            String host = uri.getHost();
            // If the referer has a host, it must match the server name of the current request
            if (host != null && !host.equalsIgnoreCase(request.getServerName())) {
                return "redirect:" + fallbackPath;
            }
            String path = uri.getRawPath();
            if (path == null || !path.startsWith("/") || path.startsWith("//")) {
                return "redirect:" + fallbackPath;
            }
            if (path.contains("/admin/switch-course")) {
                return "redirect:" + fallbackPath;
            }
            String query = uri.getRawQuery();
            return "redirect:" + path + (query != null && !query.isBlank() ? "?" + query : "");
        } catch (Exception e) {
            return "redirect:" + fallbackPath;
        }
    }

    @PostMapping("/api/set-course/{courseId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> setCourseApi(@PathVariable("courseId") Long courseId) {
        Map<String, Object> body = new LinkedHashMap<>();
        boolean switched = courseScopeService.setActiveCourseIdForCurrentUser(courseId);
        if (!switched) {
            body.put("success", false);
            body.put("message", "You are not authorized to switch to that course.");
            return ResponseEntity.status(403).body(body);
        }

        Course activeCourse = courseScopeService.getActiveCourseForCurrentUser();
        body.put("success", true);
        body.put("activeCourseId", courseScopeService.getActiveCourseIdForCurrentUser());
        body.put("courseCode", activeCourse != null ? activeCourse.getCourseCode() : null);
        body.put("courseName", activeCourse != null ? activeCourse.getCourseName() : null);
        return ResponseEntity.ok(body);
    }

    private void refreshAuthentication(String email) {
        try {
            UserDetails userDetails = userDetailsService.loadUserByUsername(email);
            Authentication newAuth = new UsernamePasswordAuthenticationToken(
                    userDetails,
                    userDetails.getPassword(),
                    userDetails.getAuthorities());
            SecurityContextHolder.getContext().setAuthentication(newAuth);
            System.out.println(
                    "DEBUG: Authentication refreshed for " + email + ". New roles: " + userDetails.getAuthorities());
        } catch (Exception e) {
            System.err.println("DEBUG: Failed to refresh authentication: " + e.getMessage());
        }
    }

    @PostMapping("/assign-role")
    public String assignRole(
            @RequestParam("email") String email,
            @RequestParam("targetRole") String targetRole,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        System.out.println("DEBUG: assignRole called for email: " + email + ", role: " + targetRole);
        try {
            adminService.addRole(email, targetRole, request);

            // Refresh authentication if the user is assigning a role to themselves
            String loggedInEmail = getLoggedInUsername();
            if (loggedInEmail.equalsIgnoreCase(email)) {
                refreshAuthentication(email);
            }

            redirectAttributes.addFlashAttribute("successMessage",
                    "User " + email + " successfully assigned " + targetRole + " role!");
        } catch (RuntimeException e) {
            System.err.println("DEBUG: Role assignation error: " + e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage", "Role assignation failed: " + e.getMessage());
        }

        return safeRedirect(request, "/admin/manage-users");
    }

    // transform data (objects) and reorganizes it
    public Map<String, Map<String, List<Object>>> groupAssessmentComponents(Assessment assessment) {
        Map<String, Map<String, List<Object>>> grouped = new LinkedHashMap<>();
        final String DUMMY_KEY = "ASSESSMENT_GROUPING";

        Map<String, List<Object>> innerGroup = new LinkedHashMap<>();

        if (assessment.getRubrics() != null) {
            for (Rubric rubric : assessment.getRubrics()) {
                String assessType = rubric.getAssessmentTypes();

                innerGroup.computeIfAbsent(assessType, k -> new ArrayList<>())
                        .add(rubric);
            }
        }

        grouped.put(DUMMY_KEY, innerGroup);
        return grouped;
    }

    // check component tu rubric ke tak
    public boolean isRubricType(Object component) {
        return component instanceof Rubric;
    }

    @GetMapping("/manage-assessments")
    public String manageAssessmentsRedirect() {
        return "redirect:/rubrics/manage";
    }

    @GetMapping("/assessments/manage")
    public String assessmentsManageRedirect() {
        return "redirect:/rubrics/manage";
    }

    // gathering data from various services and pass it to admin_home
    @GetMapping("/home")
    public String adminHome(Model model) {
        List<Course> managedCourses = getManagedCoursesForCurrentAdmin();
        Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();
        Set<Long> managedCourseIds = managedCourses.stream()
                .map(Course::getId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        List<Assessment> allAssessments = activeCourseId == null
                ? List.of()
                : assessmentService.findAllAssessmentsWithRubricsByCourseId(activeCourseId);

        Set<Long> managedAssessmentIds = allAssessments.stream()
                .map(Assessment::getId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Function<Assessment, Map<String, Map<String, List<Object>>>> componentGrouper = this::groupAssessmentComponents;
        model.addAttribute("groupAssessmentComponents", componentGrouper);

        Function<Object, Boolean> rubricChecker = this::isRubricType;
        model.addAttribute("isRubricType", rubricChecker);

        long nowMillis = System.currentTimeMillis();
        List<Deadline> allDeadlines = activeCourseId == null
                ? List.of()
                : deadlineService.getDeadlinesByCourseId(activeCourseId);
        model.addAttribute("allAssessments", allAssessments);
        model.addAttribute("adminUsername", getLoggedInUsername());
        model.addAttribute("allDeadlines", allDeadlines);
        model.addAttribute("deadlines", allDeadlines.stream()
                .filter(d -> d.getAssessmentId() == null || managedAssessmentIds.contains(d.getAssessmentId()))
                .filter(d -> {
                    if (d.getDate() == null)
                        return false;
                    long close = d.getDate().getTime();
                    // If it's exactly midnight, assume it means the whole day and add 23:59:59
                    if (close % 86400000L == 0 || (d.getAssessmentId() == null)) {
                        close += 86399999L;
                    }
                    long open = d.getOpenDate() != null ? d.getOpenDate().getTime() : 0;
                    return nowMillis >= open && nowMillis <= close;
                })
                .collect(Collectors.toList()));

        model.addAttribute("managedCourses", managedCourses);
        model.addAttribute("managedCourseCount", managedCourseIds.size());
        model.addAttribute("activeCourseId", activeCourseId);
        model.addAttribute("activeCourse", courseScopeService.getActiveCourseForCurrentUser());

        if (!model.containsAttribute("deadlineToSave")) {
            model.addAttribute("deadlineToSave", new com.capstone.adproject.model.Deadline());
        }
        return "admin_home";
    }

    @GetMapping("/progress-tracking")
    public String selectAssessmentForProgressTracking(Model model) {
        Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();
        List<Assessment> assessments = activeCourseId == null
                ? List.of()
                : assessmentService.findAllAssessmentsWithRubricsByCourseId(activeCourseId);

        Map<Long, String> assessorTypes = new java.util.HashMap<>();
        Map<Long, Map<String, Long>> commentStats = new java.util.HashMap<>();
        for (Assessment assessment : assessments) {
            assessorTypes.put(assessment.getId(), progressTrackingService.getAssessorTypes(assessment));
            commentStats.put(assessment.getId(), assessmentCommentService.getModerationStats(assessment.getId()));
        }

        model.addAttribute("assessments", assessments);
        model.addAttribute("assessorTypes", assessorTypes);
        model.addAttribute("commentStats", commentStats);
        model.addAttribute("adminUsername", getLoggedInUsername());
        return "admin_progress_tracking_select";
    }

    @GetMapping("/progress-tracking/{assessmentId}")
    public String viewProgressTracking(
            @PathVariable("assessmentId") Long assessmentId,
            @RequestParam(value = "tab", required = false, defaultValue = "progress") String tab,
            @RequestParam(value = "filter", required = false, defaultValue = "all") String filter,
            @RequestParam(value = "roleFilter", required = false, defaultValue = "all") String roleFilter,
            @RequestParam(value = "groupId", required = false) Long groupId,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "evalGroupId", required = false) Long evalGroupId,
            @RequestParam(value = "evalStudentId", required = false) Long evalStudentId,
            @RequestParam(value = "evalRubricId", required = false) Long evalRubricId,
            @RequestParam(value = "evalAssessorId", required = false) Long evalAssessorId,
            @RequestParam(value = "evalAll", required = false, defaultValue = "false") boolean evalAll,
            Model model,
            RedirectAttributes redirectAttributes) {

        Assessment assessment = assessmentService.getAssessmentById(assessmentId)
                .orElse(null);

        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Assessment not found or you are not authorized to view it.");
            return "redirect:/admin/progress-tracking";
        }

        if ("evaluations".equals(tab)) {
            addEvaluationsTabModel(model, assessment, evalGroupId, evalStudentId, evalRubricId, evalAssessorId, evalAll);
        }

        Map<String, Object> lecturerProgress = progressTrackingService.getLecturerProgress(assessment);
        Map<String, Object> studentProgress = progressTrackingService.getStudentProgress(assessment);

        Map<String, Long> moderationStats = assessmentCommentService.getModerationStats(assessmentId);
        List<AssessmentComment> moderationComments = assessmentCommentService.getCommentsForModeration(
                assessmentId, filter, roleFilter, groupId, search);

        Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();
        List<Group> courseGroups = activeCourseId != null ? groupRepository.findByCourseId(activeCourseId) : List.of();

        Map<String, Object> submissionMappingData = assessmentSubmissionService.getSubmissionMappingOverview(assessment);

        model.addAttribute("assessment", assessment);
        model.addAttribute("lecturerProgress", lecturerProgress);
        model.addAttribute("studentProgress", studentProgress);
        model.addAttribute("moderationStats", moderationStats);
        model.addAttribute("moderationComments", moderationComments);
        model.addAttribute("courseGroups", courseGroups);
        model.addAttribute("submissionMappingData", submissionMappingData);
        model.addAttribute("activeTab", tab);
        model.addAttribute("currentFilter", filter);
        model.addAttribute("currentRoleFilter", roleFilter);
        model.addAttribute("currentGroupId", groupId);
        model.addAttribute("currentSearch", search != null ? search : "");
        model.addAttribute("adminUsername", getLoggedInUsername());

        return "admin_progress_tracking_view";
    }

    /** The assessment picker on the Evaluations tab: switching assessment starts afresh, otherwise keep the filters. */
    @GetMapping("/progress-tracking/evaluations")
    public String pickEvaluations(
            @RequestParam("assessmentId") Long assessmentId,
            @RequestParam(value = "currentAssessmentId", required = false) Long currentAssessmentId,
            @RequestParam(value = "evalGroupId", required = false) Long evalGroupId,
            @RequestParam(value = "evalStudentId", required = false) Long evalStudentId,
            @RequestParam(value = "evalRubricId", required = false) Long evalRubricId,
            @RequestParam(value = "evalAssessorId", required = false) Long evalAssessorId,
            @RequestParam(value = "evalAll", required = false, defaultValue = "false") boolean evalAll) {
        boolean sameAssessment = assessmentId.equals(currentAssessmentId);
        if (sameAssessment && evalAll) {
            // "Show all" means every finished evaluation: the other choices are dropped, not combined with it.
            return "redirect:" + evaluationsUrl(assessmentId, null, null, null, null) + "&evalAll=true";
        }
        return "redirect:" + evaluationsUrl(assessmentId,
                sameAssessment ? evalGroupId : null,
                sameAssessment ? evalStudentId : null,
                sameAssessment ? evalRubricId : null,
                sameAssessment ? evalAssessorId : null);
    }

    /** Permanently deletes one finished evaluation. Admins can read and delete evaluations, never edit them. */
    @PostMapping("/progress-tracking/{assessmentId}/evaluations/delete")
    public String deleteEvaluation(
            @PathVariable Long assessmentId,
            @RequestParam("evaluatorKind") String evaluatorKind,
            @RequestParam("evaluatorId") Long evaluatorId,
            @RequestParam(value = "rubricId", required = false) Long rubricId,
            @RequestParam("assessmentType") String assessmentType,
            @RequestParam("targetIds") List<Long> targetIds,
            @RequestParam(value = "reason", required = false) String reason,
            @RequestParam(value = "evalGroupId", required = false) Long evalGroupId,
            @RequestParam(value = "evalStudentId", required = false) Long evalStudentId,
            @RequestParam(value = "evalRubricId", required = false) Long evalRubricId,
            @RequestParam(value = "evalAssessorId", required = false) Long evalAssessorId,
            @RequestParam(value = "evalAll", required = false, defaultValue = "false") boolean evalAll,
            RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }
        try {
            int removed = progressTrackingService.deleteEvaluation(assessment, evaluatorKind, evaluatorId, rubricId,
                    assessmentType, targetIds, reason, getLoggedInUsername());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Evaluation deleted (" + removed + " mark" + (removed == 1 ? "" : "s") + "). It is kept in the deletion record below.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        if (evalAll) {
            return "redirect:" + evaluationsUrl(assessmentId, null, null, null, null) + "&evalAll=true";
        }
        return "redirect:" + evaluationsUrl(assessmentId, evalGroupId, evalStudentId, evalRubricId, evalAssessorId);
    }

    private String evaluationsUrl(Long assessmentId, Long groupId, Long studentId, Long rubricId, Long assessorId) {
        StringBuilder url = new StringBuilder("/admin/progress-tracking/").append(assessmentId).append("?tab=evaluations");
        if (groupId != null) {
            url.append("&evalGroupId=").append(groupId);
        }
        if (studentId != null) {
            url.append("&evalStudentId=").append(studentId);
        }
        if (rubricId != null) {
            url.append("&evalRubricId=").append(rubricId);
        }
        if (assessorId != null) {
            url.append("&evalAssessorId=").append(assessorId);
        }
        return url.toString();
    }

    /** Most evaluations listed at once when "show all" is used; narrowing the choice shows the rest. */
    private static final int MAX_EVALUATIONS_SHOWN = 200;

    private void addEvaluationsTabModel(Model model, Assessment assessment, Long groupId, Long studentId, Long rubricId,
                                        Long assessorId, boolean showAll) {
        if (showAll) {
            // "Show all" lists every finished evaluation, whatever else is in the address.
            groupId = null;
            studentId = null;
            rubricId = null;
            assessorId = null;
        }
        Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();
        List<Assessment> courseAssessments = activeCourseId == null
                ? List.of()
                : assessmentService.findAllAssessmentsWithRubricsByCourseId(activeCourseId);
        boolean picked = groupId != null || studentId != null || rubricId != null || assessorId != null || showAll;

        model.addAttribute("courseAssessments", courseAssessments);
        model.addAttribute("evaluationStudents", progressTrackingService.getEvaluationStudents(assessment));
        model.addAttribute("evaluationRubrics", assessment.getRubrics());
        model.addAttribute("evalGroupId", groupId);
        model.addAttribute("evalStudentId", studentId);
        model.addAttribute("evalRubricId", rubricId);
        model.addAttribute("evaluationAssessors", progressTrackingService.getEvaluationAssessors(assessment));
        model.addAttribute("evalAssessorId", assessorId);
        model.addAttribute("evaluationsPicked", picked);
        List<ProgressTrackingService.EvaluationRow> found = picked
                ? progressTrackingService.findEvaluations(assessment, groupId, studentId, rubricId, assessorId)
                : List.of();
        boolean truncated = found.size() > MAX_EVALUATIONS_SHOWN;
        model.addAttribute("evaluations", truncated ? found.subList(0, MAX_EVALUATIONS_SHOWN) : found);
        model.addAttribute("evaluationsTruncated", truncated);
        model.addAttribute("evaluationsTotal", found.size());
        model.addAttribute("evalAll", showAll);
        model.addAttribute("markCounts", progressTrackingService.markCounts(assessment));
        model.addAttribute("recentDeletions", progressTrackingService.recentDeletions(assessment.getId()));
    }

    @PostMapping("/comments/{commentId}/approve")
    public Object approveComment(@PathVariable Long commentId,
                                 @RequestParam Long assessmentId,
                                 @RequestParam(required = false, defaultValue = "comments") String tab,
                                 @RequestParam(required = false, defaultValue = "all") String filter,
                                 HttpServletRequest request,
                                 RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        boolean isAjax = isAjaxRequest(request);

        if (assessment == null || !ownsAssessment(assessment) || !commentBelongsToAssessment(commentId, assessmentId)) {
            if (isAjax) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("success", false, "message", "Unauthorized access."));
            }
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }

        assessmentCommentService.approveComment(commentId, getLoggedInUsername());
        Map<String, Long> stats = assessmentCommentService.getModerationStats(assessmentId);

        if (isAjax) {
            Map<String, Object> resp = new HashMap<>();
            resp.put("success", true);
            resp.put("commentId", commentId);
            resp.put("isApproved", true);
            resp.put("approvalStatus", "APPROVED");
            resp.put("stats", stats);
            resp.put("message", "Comment approved. It is now visible to the student.");
            return ResponseEntity.ok(resp);
        }

        redirectAttributes.addFlashAttribute("successMessage", "Comment approved. It is now visible to the student.");
        return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=" + tab + "&filter=" + filter;
    }

    @PostMapping("/comments/{commentId}/reject")
    public Object rejectComment(@PathVariable Long commentId,
                                @RequestParam Long assessmentId,
                                @RequestParam(required = false, defaultValue = "comments") String tab,
                                @RequestParam(required = false, defaultValue = "all") String filter,
                                HttpServletRequest request,
                                RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        boolean isAjax = isAjaxRequest(request);

        if (assessment == null || !ownsAssessment(assessment) || !commentBelongsToAssessment(commentId, assessmentId)) {
            if (isAjax) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("success", false, "message", "Unauthorized access."));
            }
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }

        assessmentCommentService.rejectComment(commentId, getLoggedInUsername());
        Map<String, Long> stats = assessmentCommentService.getModerationStats(assessmentId);

        if (isAjax) {
            Map<String, Object> resp = new HashMap<>();
            resp.put("success", true);
            resp.put("commentId", commentId);
            resp.put("isApproved", false);
            resp.put("approvalStatus", "REJECTED");
            resp.put("stats", stats);
            resp.put("message", "Comment rejected and hidden from the student.");
            return ResponseEntity.ok(resp);
        }

        redirectAttributes.addFlashAttribute("successMessage", "Comment rejected and hidden from the student.");
        return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=" + tab + "&filter=" + filter;
    }

    @PostMapping("/comments/{commentId}/toggle-flag")
    public Object toggleCommentFlag(@PathVariable Long commentId,
                                    @RequestParam Long assessmentId,
                                    @RequestParam(required = false, defaultValue = "comments") String tab,
                                    @RequestParam(required = false, defaultValue = "all") String filter,
                                    HttpServletRequest request,
                                    RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        boolean isAjax = isAjaxRequest(request);

        if (assessment == null || !ownsAssessment(assessment) || !commentBelongsToAssessment(commentId, assessmentId)) {
            if (isAjax) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("success", false, "message", "Unauthorized access."));
            }
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }

        assessmentCommentService.toggleFlag(commentId);
        AssessmentComment comment = assessmentCommentService.getCommentById(commentId).orElse(null);
        boolean isFlagged = comment != null && Boolean.TRUE.equals(comment.getIsFlaggedNegative());
        Map<String, Long> stats = assessmentCommentService.getModerationStats(assessmentId);

        if (isAjax) {
            Map<String, Object> resp = new HashMap<>();
            resp.put("success", true);
            resp.put("commentId", commentId);
            resp.put("isFlagged", isFlagged);
            resp.put("flagReason", comment != null ? comment.getFlagReason() : null);
            resp.put("stats", stats);
            resp.put("message", isFlagged ? "Comment flagged as potentially negative/sarcastic." : "Comment flag removed (marked safe).");
            return ResponseEntity.ok(resp);
        }

        redirectAttributes.addFlashAttribute("successMessage", "Comment flag updated.");
        return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=" + tab + "&filter=" + filter;
    }

    private boolean isAjaxRequest(HttpServletRequest request) {
        if (request == null) return false;
        String requestedWith = request.getHeader("X-Requested-With");
        String accept = request.getHeader("Accept");
        String ajaxParam = request.getParameter("ajax");
        return "XMLHttpRequest".equalsIgnoreCase(requestedWith)
                || (accept != null && accept.contains("application/json"))
                || "true".equalsIgnoreCase(ajaxParam);
    }

    @PostMapping("/comments/assessment/{assessmentId}/bulk-approve-all")
    public String bulkApproveAllComments(@PathVariable Long assessmentId,
                                         RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }
        int count = assessmentCommentService.bulkApproveAllComments(assessmentId, getLoggedInUsername());
        redirectAttributes.addFlashAttribute("successMessage", "Bulk approved " + count + " comment(s). Students can now view their feedback.");
        return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=comments&filter=all";
    }

    @PostMapping("/comments/assessment/{assessmentId}/bulk-approve-safe")
    public String bulkApproveSafeComments(@PathVariable Long assessmentId,
                                          RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }
        int count = assessmentCommentService.bulkApproveSafeComments(assessmentId, getLoggedInUsername());
        redirectAttributes.addFlashAttribute("successMessage", count == 0
                ? "No comment qualified. Only comments the AI scan read and found fine, with high confidence, are approved this way."
                : "Approved " + count + " comment(s) the AI scan found fine. Flagged and unscanned comments were left for you.");
        return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=comments&filter=all";
    }

    /** Has the AI read the pending comments and mark the ones that need a person's look. It never approves or rejects. */
    @PostMapping("/comments/assessment/{assessmentId}/ai-scan")
    public String aiScanComments(@PathVariable Long assessmentId, RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }
        String back = "redirect:/admin/progress-tracking/" + assessmentId + "?tab=comments&filter=flagged";
        try {
            AssessmentCommentService.ScanResult result = assessmentCommentService.scanPendingComments(assessmentId);
            StringBuilder message = new StringBuilder();
            if (result.checked() == 0 && result.notChecked() == 0) {
                message.append("Nothing to scan: every pending comment has already been read.");
            } else {
                message.append("Read ").append(result.checked()).append(" comment(s); ").append(result.flagged())
                        .append(" flagged for your attention.");
                if (result.notChecked() > 0) {
                    message.append(' ').append(result.notChecked()).append(" could not be checked and stay unscanned.");
                }
            }
            if (result.remaining() > 0) {
                message.append(' ').append(result.remaining()).append(" more are waiting; scan again to continue.");
            }
            if (!result.notes().isEmpty()) {
                message.append(' ').append(String.join(" ", result.notes()));
            }
            boolean trouble = "UNAVAILABLE".equals(result.aiStatus()) || "PARTIAL".equals(result.aiStatus()) || result.notChecked() > 0;
            redirectAttributes.addFlashAttribute(trouble ? "errorMessage" : "successMessage", message.toString());
        } catch (com.capstone.adproject.service.AiServiceClient.RateLimitedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "The AI service is not set up on this server.");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "The AI scan could not run right now. Comments are unchanged; try again later.");
        }
        return back;
    }

    @PostMapping("/comments/assessment/{assessmentId}/bulk-action")
    public String bulkCommentAction(@PathVariable Long assessmentId,
                                    @RequestParam String action,
                                    @RequestParam(value = "commentIds", required = false) List<Long> commentIds,
                                    @RequestParam(required = false, defaultValue = "comments") String tab,
                                    @RequestParam(required = false, defaultValue = "all") String filter,
                                    RedirectAttributes redirectAttributes) {
        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized access.");
            return "redirect:/admin/progress-tracking";
        }
        if (commentIds == null || commentIds.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "No comments were selected for bulk action.");
            return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=" + tab + "&filter=" + filter;
        }
        List<Long> authorizedCommentIds = commentIds.stream()
                .filter(id -> commentBelongsToAssessment(id, assessmentId))
                .collect(Collectors.toList());
        if (authorizedCommentIds.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "No authorized comments were selected for bulk action.");
            return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=" + tab + "&filter=" + filter;
        }
        if ("approve".equalsIgnoreCase(action)) {
            int count = assessmentCommentService.bulkApproveComments(authorizedCommentIds, getLoggedInUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Approved " + count + " selected comment(s).");
        } else if ("reject".equalsIgnoreCase(action)) {
            int count = assessmentCommentService.bulkRejectComments(authorizedCommentIds, getLoggedInUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Rejected " + count + " selected comment(s).");
        }
        return "redirect:/admin/progress-tracking/" + assessmentId + "?tab=" + tab + "&filter=" + filter;
    }

    @GetMapping({"/assessment/{assessmentId}/submission-config", "/assessment/{assessmentId}/submission-configuration"})
    public String showAssessmentSubmissionConfig(
            @PathVariable Long assessmentId,
            Model model,
            RedirectAttributes redirectAttributes) {

        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Assessment not found or you are not authorized to access it.");
            return "redirect:/rubrics/manage";
        }

        List<Assessment> courseAssessments = List.of();
        if (assessment.getCourse() != null && assessment.getCourse().getId() != null) {
            courseAssessments = assessmentService.findAllAssessmentsWithRubricsByCourseId(assessment.getCourse().getId())
                    .stream()
                    .filter(a -> a != null && !a.getId().equals(assessment.getId()))
                    .collect(Collectors.toList());
        }

        model.addAttribute("assessment", assessment);
        model.addAttribute("courseAssessments", courseAssessments);
        model.addAttribute("adminUsername", getLoggedInUsername());

        return "assessment_submission_configuration";
    }

    @PostMapping({"/assessment/{assessmentId}/submission-config", "/assessment/{assessmentId}/submission-configuration"})
    public String saveAssessmentSubmissionConfig(
            @PathVariable Long assessmentId,
            @RequestParam(value = "requiresSubmission", defaultValue = "false") boolean requiresSubmission,
            @RequestParam(value = "submissionMode", defaultValue = "DIRECT") String submissionMode,
            @RequestParam(value = "submissionSourceAssessmentId", required = false) Long submissionSourceAssessmentId,
            @RequestParam(value = "submissionTitle", required = false) String submissionTitle,
            @RequestParam(value = "submissionScope", defaultValue = "GROUP") String submissionScope,
            @RequestParam(value = "maxFileSizeMb", defaultValue = "50") Integer maxFileSizeMb,
            @RequestParam(value = "submissionInstructions", required = false) String submissionInstructions,
            @RequestParam(value = "submissionOpenAt", required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime submissionOpenAt,
            @RequestParam(value = "submissionDeadline", required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime submissionDeadline,
            @RequestParam(value = "returnUrl", required = false) String returnUrl,
            RedirectAttributes redirectAttributes) {

        Assessment assessment = assessmentService.getAssessmentById(assessmentId).orElse(null);
        if (assessment == null || !ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Assessment not found or you are not authorized to edit it.");
            return "redirect:/rubrics/manage";
        }

        assessment.setRequiresSubmission(requiresSubmission);
        if (requiresSubmission && "SHARED".equalsIgnoreCase(submissionMode) && submissionSourceAssessmentId != null && submissionSourceAssessmentId > 0) {
            Assessment sourceAssessment = assessmentService.getAssessmentById(submissionSourceAssessmentId).orElse(null);
            if (sourceAssessment != null && ownsAssessment(sourceAssessment) && !sourceAssessment.getId().equals(assessment.getId())) {
                assessment.setSubmissionSourceAssessment(sourceAssessment);
            } else {
                assessment.setSubmissionSourceAssessment(null);
            }
        } else {
            assessment.setSubmissionSourceAssessment(null);
        }

        if (requiresSubmission && submissionOpenAt != null && submissionDeadline != null
                && submissionDeadline.isBefore(submissionOpenAt)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Submission deadline cannot be earlier than the submission open date and time.");
            return "redirect:/admin/assessment/" + assessmentId + "/submission-config";
        }

        assessment.setSubmissionTitle(submissionTitle != null && !submissionTitle.trim().isEmpty() ? HtmlSanitizerUtil.sanitizePlainText(submissionTitle.trim()) : null);
        assessment.setSubmissionScope(submissionScope != null ? submissionScope : "GROUP");
        assessment.setSubmissionInstructions(submissionInstructions != null ? HtmlSanitizerUtil.sanitizePlainText(submissionInstructions.trim()) : null);
        assessment.setSubmissionOpenAt(submissionOpenAt);
        assessment.setSubmissionDeadline(submissionDeadline);

        int cappedMaxMb = maxFileSizeMb != null ? Math.min(Math.max(1, maxFileSizeMb), 50) : 50;
        assessment.setMaxFileSizeMb(cappedMaxMb);

        rubricService.saveAssessment(assessment);
        redirectAttributes.addFlashAttribute("successMessage", "Report submission configuration saved successfully.");

        if (returnUrl != null && !returnUrl.isBlank()) {
            return "redirect:" + returnUrl;
        }
        return "redirect:/admin/assessment/" + assessmentId + "/submission-config";
    }

    @GetMapping("/submissions/{submissionId}/file")
    public ResponseEntity<Resource> downloadSubmissionFileAdmin(
            @PathVariable Long submissionId,
            RedirectAttributes redirectAttributes) {

        var submissionOpt = assessmentSubmissionService.getSubmissionById(submissionId);
        if (submissionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var submission = submissionOpt.get();
        if (!ownsAssessment(submission.getAssessment())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Resource resource;
        try {
            resource = assessmentSubmissionService.getSubmissionFileResource(submission);
        } catch (org.springframework.web.server.ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + submission.getOriginalFileName() + "\"")
                .body(resource);
    }

    @GetMapping("/submissions/{submissionId}/view")
    public String viewSubmissionDoodlesAdmin(
            @PathVariable Long submissionId,
            Model model,
            RedirectAttributes redirectAttributes) {

        var submissionOpt = assessmentSubmissionService.getSubmissionById(submissionId);
        if (submissionOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Submission not found.");
            return "redirect:/admin/progress-tracking";
        }

        var submission = submissionOpt.get();
        Assessment assessment = submission.getAssessment();
        if (!ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to view this submission.");
            return "redirect:/admin/progress-tracking";
        }

        model.addAttribute("assessment", assessment);
        model.addAttribute("submission", submission);
        model.addAttribute("pdfUrl", "/admin/submissions/" + submissionId + "/file");
        model.addAttribute("annotationsUrl", "/admin/submissions/" + submissionId + "/annotations");
        model.addAttribute("readOnly", true);
        model.addAttribute("isAdminView", true);

        return "student_submission_view";
    }

    @GetMapping("/submissions/{submissionId}/annotations")
    @ResponseBody
    @Transactional(readOnly = true)
    public ResponseEntity<List<SubmissionAnnotation>> getSubmissionAnnotationsAdmin(
            @PathVariable Long submissionId) {

        var submissionOpt = assessmentSubmissionService.getSubmissionById(submissionId);
        if (submissionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var submission = submissionOpt.get();
        if (!ownsAssessment(submission.getAssessment())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        List<SubmissionAnnotation> annotations =
                assessmentSubmissionService.getAnnotationsForSubmission(submission);

        return ResponseEntity.ok(annotations);
    }

    @GetMapping("/lecturer-assignments/{assessmentId}")
    @Transactional
    public String showLecturerAssignmentPage(
            @PathVariable("assessmentId") Long assessmentId,
            Model model,
            RedirectAttributes redirectAttributes) {

        Assessment assessment = rubricService.findAssessmentById(assessmentId);
        if (assessment == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Assessment not found");
            return "redirect:/admin/home";
        }
        if (!ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to access this assessment.");
            return "redirect:/admin/home";
        }

        Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();
        List<Group> allGroups = activeCourseId == null
                ? List.of()
                : groupRepository.findAllWithStudentsByCourseId(activeCourseId);
        List<Student> allStudents = adminService.getAllStudents();
        List<Lecturer> allLecturers = adminService.getAllLecturers();
        Map<Long, List<Student>> groupStudentsMap = allGroups.stream()
                .collect(Collectors.toMap(
                        Group::getId,
                        group -> adminService.getStudentsByGroup(group),
                        (left, right) -> left,
                        java.util.LinkedHashMap::new));

        List<LecturerGroupAssignment> existingAssignments = assignmentRepository.findByAssessment(assessment);
        List<LecturerRubricAssignment> existingRubricAssignments = rubricAssignmentRepository
                .findByAssessment(assessment);
        List<LecturerStudentAssignment> existingStudentAssignments = studentAssignmentRepository
                .findByAssessment(assessment);

        Map<Long, List<Lecturer>> groupLecturerMap = new java.util.HashMap<>();
        for (Group group : allGroups) {
            List<Lecturer> assignedLecturers = existingAssignments.stream()
                    .filter(a -> a.getGroup() != null && a.getGroup().getId().equals(group.getId()))
                    .map(LecturerGroupAssignment::getLecturer)
                    .collect(Collectors.toList());
            groupLecturerMap.put(group.getId(), assignedLecturers);
        }

        Map<Long, List<Lecturer>> rubricLecturerMap = new java.util.HashMap<>();
        if (assessment.getRubrics() != null) {
            for (Rubric rubric : assessment.getRubrics()) {
                List<Lecturer> assignedLecturers = existingRubricAssignments.stream()
                        .filter(a -> a.getRubric() != null && a.getRubric().getId().equals(rubric.getId()))
                        .map(LecturerRubricAssignment::getLecturer)
                        .collect(Collectors.toList());
                rubricLecturerMap.put(rubric.getId(), assignedLecturers);
            }
        }

        Map<Long, List<Lecturer>> studentLecturerMap = new java.util.HashMap<>();
        for (Student student : allStudents) {
            List<Lecturer> assignedLecturers = existingStudentAssignments.stream()
                    .filter(a -> a.getStudent() != null && a.getStudent().getId().equals(student.getId()))
                    .map(LecturerStudentAssignment::getLecturer)
                    .collect(Collectors.toList());
            studentLecturerMap.put(student.getId(), assignedLecturers);
        }

        String assignmentMode = "GROUP";
        if (!existingStudentAssignments.isEmpty()) {
            assignmentMode = "STUDENT";
            groupLecturerMap.clear();
            rubricLecturerMap.clear();
        } else if (!existingRubricAssignments.isEmpty()) {
            assignmentMode = "RUBRIC";
            groupLecturerMap.clear();
            studentLecturerMap.clear();
        } else {
            rubricLecturerMap.clear();
            studentLecturerMap.clear();
        }

        model.addAttribute("assignmentMode", assignmentMode);
        model.addAttribute("assessment", assessment);
        model.addAttribute("allGroups", allGroups);
        model.addAttribute("allStudents", allStudents);
        model.addAttribute("groupStudentsMap", groupStudentsMap);
        model.addAttribute("studentGroupMap", adminService.getStudentGroupMapForActiveCourse(allStudents));
        model.addAttribute("allLecturers", allLecturers);
        model.addAttribute("groupLecturerMap", groupLecturerMap);
        model.addAttribute("rubricLecturerMap", rubricLecturerMap);
        model.addAttribute("studentLecturerMap", studentLecturerMap);
        model.addAttribute("adminUsername", getLoggedInUsername());

        return "admin_assign_lecturers";
    }

    @GetMapping("/student-assignments/{assessmentId}")
    @Transactional
    public String showStudentAssignmentPage(
            @PathVariable("assessmentId") Long assessmentId,
            Model model,
            RedirectAttributes redirectAttributes) {

        Assessment assessment = rubricService.findAssessmentById(assessmentId);
        if (assessment == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Assessment not found");
            return "redirect:/admin/home";
        }
        if (!ownsAssessment(assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to access this assessment.");
            return "redirect:/admin/home";
        }

        List<Student> allStudents = adminService.getAllStudents();
        List<StudentAssessmentAssignment> assignments = studentAssessmentAssignmentRepository
                .findByAssessment(assessment);

        Set<Long> selfAssignedStudentIds = assignments.stream()
                .filter(a -> a.getStudent() != null && a.getStudent().getId() != null
                        && Boolean.TRUE.equals(a.getSelfAssessment()))
                .map(a -> a.getStudent().getId())
                .collect(Collectors.toSet());

        Set<Long> peerAssignedStudentIds = assignments.stream()
                .filter(a -> a.getStudent() != null && a.getStudent().getId() != null
                        && Boolean.TRUE.equals(a.getPeerAssessment()))
                .map(a -> a.getStudent().getId())
                .collect(Collectors.toSet());

        Set<Long> groupAssignedStudentIds = assignments.stream()
                .filter(a -> a.getStudent() != null && a.getStudent().getId() != null
                        && Boolean.TRUE.equals(a.getGroupAssessment()))
                .map(a -> a.getStudent().getId())
                .collect(Collectors.toSet());

        model.addAttribute("assessment", assessment);
        model.addAttribute("allStudents", allStudents);
        model.addAttribute("studentGroupMap", adminService.getStudentGroupMapForActiveCourse(allStudents));
        model.addAttribute("selfAssignedStudentIds", selfAssignedStudentIds);
        model.addAttribute("peerAssignedStudentIds", peerAssignedStudentIds);
        model.addAttribute("groupAssignedStudentIds", groupAssignedStudentIds);
        model.addAttribute("adminUsername", getLoggedInUsername());

        return "admin_assign_students";
    }

    @PostMapping("/student-assignments/{assessmentId}/save")
    @Transactional
    public String saveStudentAssignments(
            @PathVariable("assessmentId") Long assessmentId,
            @RequestParam(value = "selfStudentIds", required = false) List<Long> selfStudentIds,
            @RequestParam(value = "peerStudentIds", required = false) List<Long> peerStudentIds,
            @RequestParam(value = "groupStudentIds", required = false) List<Long> groupStudentIds,
            RedirectAttributes redirectAttributes) {
        try {
            Assessment assessment = rubricService.findAssessmentById(assessmentId);
            if (assessment == null) {
                redirectAttributes.addFlashAttribute("errorMessage", "Assessment not found");
                return "redirect:/admin/home";
            }
            if (!ownsAssessment(assessment)) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "You are not authorized to modify this assessment.");
                return "redirect:/admin/home";
            }

            studentAssessmentAssignmentRepository.deleteByAssessment(assessment);
            studentAssessmentAssignmentRepository.flush();

            Set<Long> allIds = new HashSet<>();
            if (selfStudentIds != null)
                allIds.addAll(selfStudentIds);
            if (peerStudentIds != null)
                allIds.addAll(peerStudentIds);
            if (groupStudentIds != null)
                allIds.addAll(groupStudentIds);

            if (!allIds.isEmpty()) {
                List<StudentAssessmentAssignment> assignmentsToSave = new ArrayList<>();

                for (Long studentId : allIds) {
                    Student student = adminService.findStudentById(studentId)
                            .orElseThrow(() -> new RuntimeException("Student not found: " + studentId));
                    if (!ownsStudent(student)) {
                        throw new RuntimeException("Unauthorized student access: " + studentId);
                    }

                    StudentAssessmentAssignment assignment = new StudentAssessmentAssignment();
                    assignment.setAssessment(assessment);
                    assignment.setStudent(student);
                    assignment.setSelfAssessment(selfStudentIds != null && selfStudentIds.contains(studentId));
                    assignment.setPeerAssessment(peerStudentIds != null && peerStudentIds.contains(studentId));
                    assignment.setGroupAssessment(groupStudentIds != null && groupStudentIds.contains(studentId));
                    assignmentsToSave.add(assignment);
                }

                studentAssessmentAssignmentRepository.saveAll(assignmentsToSave);
            }

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Student assignments saved successfully for " + assessment.getTitle() + "!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error saving student assignments: " + e.getMessage());
            return "redirect:/admin/student-assignments/" + assessmentId;
        }

        return "redirect:/rubrics/view/" + assessmentId;
    }

    // save lecturer assignments
    @PostMapping("/lecturer-assignments/{assessmentId}/save")
    @Transactional
    public String saveLecturerAssignments(
            @PathVariable("assessmentId") Long assessmentId,
            @RequestParam Map<String, String> allParams,
            RedirectAttributes redirectAttributes) {

        try {
            Assessment assessment = rubricService.findAssessmentById(assessmentId);
            if (assessment == null) {
                redirectAttributes.addFlashAttribute("errorMessage", "Assessment not found");
                return "redirect:/admin/home";
            }
            if (!ownsAssessment(assessment)) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "You are not authorized to modify this assessment.");
                return "redirect:/admin/home";
            }

            Set<String> previouslyAssignedEmails = new HashSet<>();
            assignmentRepository.findByAssessment(assessment).forEach(a -> {
                if (a.getLecturer() != null && a.getLecturer().getEmail() != null) {
                    previouslyAssignedEmails.add(a.getLecturer().getEmail());
                }
            });
            rubricAssignmentRepository.findByAssessment(assessment).forEach(a -> {
                if (a.getLecturer() != null && a.getLecturer().getEmail() != null) {
                    previouslyAssignedEmails.add(a.getLecturer().getEmail());
                }
            });
            studentAssignmentRepository.findByAssessment(assessment).forEach(a -> {
                if (a.getLecturer() != null && a.getLecturer().getEmail() != null) {
                    previouslyAssignedEmails.add(a.getLecturer().getEmail());
                }
            });

            // Delete old assignment existing untuk assessment
            assignmentRepository.deleteByAssessment(assessment);
            assignmentRepository.flush();

            // Delete old rubric assignment existing untuk assessment
            rubricAssignmentRepository.deleteByAssessment(assessment);
            rubricAssignmentRepository.flush();

            studentAssignmentRepository.deleteByAssessment(assessment);
            studentAssignmentRepository.flush();

            // Temporary map to figure out which lecturers belong to which groups based on
            // the form data.
            Map<Long, List<Long>> groupLecturerAssignments = new java.util.HashMap<>();
            Map<Long, List<Long>> rubricLecturerAssignments = new java.util.HashMap<>();
            Map<Long, List<Long>> studentLecturerAssignments = new java.util.HashMap<>();

            String assignmentMode = allParams.getOrDefault("assignmentMode", "GROUP");
            Set<String> currentlyAssignedEmails = new HashSet<>();

            for (Map.Entry<String, String> entry : allParams.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();

                if ("GROUP".equals(assignmentMode) && key.startsWith("group_") && key.contains("_lecturer_")) {
                    if (value == null || value.trim().isEmpty() || value.equals("none")) {
                        continue; // Skip empty assignments
                    }

                    String[] parts = key.split("_");
                    Long groupId = Long.valueOf(parts[1]);
                    Long lecturerId = Long.valueOf(value);

                    groupLecturerAssignments
                            .computeIfAbsent(groupId, k -> new ArrayList<>())
                            .add(lecturerId);
                } else if ("RUBRIC".equals(assignmentMode) && key.startsWith("rubric_") && key.contains("_lecturer_")) {
                    if (value == null || value.trim().isEmpty() || value.equals("none")) {
                        continue; // Skip empty assignments
                    }

                    String[] parts = key.split("_");
                    Long rubricId = Long.valueOf(parts[1]);
                    Long lecturerId = Long.valueOf(value);

                    rubricLecturerAssignments
                            .computeIfAbsent(rubricId, k -> new ArrayList<>())
                            .add(lecturerId);
                } else if ("STUDENT".equals(assignmentMode) && key.startsWith("student_")
                        && key.contains("_lecturer_")) {
                    if (value == null || value.trim().isEmpty() || value.equals("none")) {
                        continue;
                    }

                    String[] parts = key.split("_");
                    Long studentId = Long.valueOf(parts[1]);
                    Long lecturerId = Long.valueOf(value);

                    studentLecturerAssignments
                            .computeIfAbsent(studentId, k -> new ArrayList<>())
                            .add(lecturerId);
                }
            }

            if ("GROUP".equals(assignmentMode)) {
                List<LecturerGroupAssignment> assignments = new ArrayList<>();
                for (Map.Entry<Long, List<Long>> entry : groupLecturerAssignments.entrySet()) {
                    Long groupId = entry.getKey();
                    Group group = groupRepository.findById(groupId)
                            .orElseThrow(() -> new RuntimeException("Group not found: " + groupId));
                    if (!ownsGroup(group)) {
                        throw new RuntimeException("Unauthorized group access: " + groupId);
                    }

                    for (Long lecturerId : entry.getValue()) {
                        Lecturer lecturer = lecturerRepository.findById(lecturerId)
                                .orElseThrow(() -> new RuntimeException("Lecturer not found: " + lecturerId));
                        if (!ownsLecturer(lecturer)) {
                            throw new RuntimeException("Unauthorized lecturer access: " + lecturerId);
                        }

                        if (!assignmentRepository.existsByAssessmentAndGroupAndLecturer(assessment, group, lecturer)) {
                            LecturerGroupAssignment assignment = new LecturerGroupAssignment();
                            assignment.setAssessment(assessment);
                            assignment.setGroup(group);
                            assignment.setLecturer(lecturer);
                            assignments.add(assignment);
                        }
                        if (lecturer.getEmail() != null)
                            currentlyAssignedEmails.add(lecturer.getEmail());
                    }
                }

                assignmentRepository.saveAll(assignments);
            }

            if ("RUBRIC".equals(assignmentMode)) {
                List<LecturerRubricAssignment> rubricAssignments = new ArrayList<>();
                for (Map.Entry<Long, List<Long>> entry : rubricLecturerAssignments.entrySet()) {
                    Long rubricId = entry.getKey();
                    Rubric rubric = assessment.getRubrics().stream()
                            .filter(r -> r.getId().equals(rubricId))
                            .findFirst()
                            .orElseThrow(() -> new RuntimeException("Rubric not found: " + rubricId));

                    for (Long lecturerId : entry.getValue()) {
                        Lecturer lecturer = lecturerRepository.findById(lecturerId)
                                .orElseThrow(() -> new RuntimeException("Lecturer not found: " + lecturerId));
                        if (!ownsLecturer(lecturer)) {
                            throw new RuntimeException("Unauthorized lecturer access: " + lecturerId);
                        }

                        LecturerRubricAssignment assignment = new LecturerRubricAssignment();
                        assignment.setAssessment(assessment);
                        assignment.setRubric(rubric);
                        assignment.setLecturer(lecturer);
                        rubricAssignments.add(assignment);
                        if (lecturer.getEmail() != null)
                            currentlyAssignedEmails.add(lecturer.getEmail());
                    }
                }

                rubricAssignmentRepository.saveAll(rubricAssignments);
            }

            if ("STUDENT".equals(assignmentMode)) {
                List<LecturerStudentAssignment> studentAssignments = new ArrayList<>();
                for (Map.Entry<Long, List<Long>> entry : studentLecturerAssignments.entrySet()) {
                    Long studentId = entry.getKey();
                    Student student = adminService.findStudentById(studentId)
                            .orElseThrow(() -> new RuntimeException("Student not found: " + studentId));
                    if (!ownsStudent(student)) {
                        throw new RuntimeException("Unauthorized student access: " + studentId);
                    }

                    for (Long lecturerId : entry.getValue()) {
                        Lecturer lecturer = lecturerRepository.findById(lecturerId)
                                .orElseThrow(() -> new RuntimeException("Lecturer not found: " + lecturerId));
                        if (!ownsLecturer(lecturer)) {
                            throw new RuntimeException("Unauthorized lecturer access: " + lecturerId);
                        }

                        if (!studentAssignmentRepository.existsByAssessmentAndStudentAndLecturer(assessment, student,
                                lecturer)) {
                            LecturerStudentAssignment assignment = new LecturerStudentAssignment();
                            assignment.setAssessment(assessment);
                            assignment.setStudent(student);
                            assignment.setLecturer(lecturer);
                            studentAssignments.add(assignment);
                        }
                        if (lecturer.getEmail() != null)
                            currentlyAssignedEmails.add(lecturer.getEmail());
                    }
                }

                studentAssignmentRepository.saveAll(studentAssignments);
            }

            Set<String> newlyAssignedEmails = new HashSet<>(currentlyAssignedEmails);
            newlyAssignedEmails.removeAll(previouslyAssignedEmails);

            if (!newlyAssignedEmails.isEmpty()) {
                List<Deadline> deadlines = deadlineService.getDeadlinesByAssessmentId(assessmentId);
                Deadline applicableDeadline = null;
                long nowMillis = System.currentTimeMillis();
                for (Deadline d : deadlines) {
                    String type = d.getAssessorType();
                    if (type == null || "LECTURER".equalsIgnoreCase(type) || "GENERAL".equalsIgnoreCase(type)
                            || "SUPERVISOR".equalsIgnoreCase(type)) {
                        long open = d.getOpenDate() != null ? d.getOpenDate().getTime() : 0;
                        long close = d.getDate() != null ? d.getDate().getTime() + 86399999L : Long.MAX_VALUE;
                        if (nowMillis >= open && nowMillis <= close) {
                            applicableDeadline = d;
                            break;
                        }
                    }
                }
                if (applicableDeadline != null) {
                    String title = applicableDeadline.getTitle() != null && !applicableDeadline.getTitle().isEmpty()
                            ? applicableDeadline.getTitle()
                            : assessment.getTitle();
                    String subject = "Assessment Now Open: " + title;
                    String message = "Hello,\n\nThe assessment '" + title + "' is now open for evaluation.\n"
                            + "You have been assigned as an evaluator. Please log in to the Assessment Administration System to complete your tasks.\n\n"
                            + "Deadline closes on: "
                            + new SimpleDateFormat("yyyy-MM-dd").format(applicableDeadline.getDate())
                            + "\n\nBest regards,\nUTM AAS Admin";
                    for (String email : newlyAssignedEmails) {
                        try {
                            emailService.sendDeadlineEmail(email, subject, message);
                        } catch (Exception e) {
                            System.err.println("Failed to send assignment email to " + email);
                        }
                    }
                }
            }

            redirectAttributes.addFlashAttribute("successMessage",
                    "Lecturer assignments saved successfully for " + assessment.getTitle() + "!");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Error saving assignments: " + e.getMessage());
            return "redirect:/admin/lecturer-assignments/" + assessmentId;
        }

        return "redirect:/rubrics/view/" + assessmentId;
    }

    @GetMapping("/group-assignment")
    public String groupAssignmentPage(Model model) {

        List<Student> unassignedStudents = adminService.getStudentsWithoutGroup();
        List<Lecturer> managedLecturers = adminService.getAllLecturers();
        List<Group> managedGroups = adminService.getAllGroups();
        List<Student> managedStudents = adminService.getAllStudents();

        model.addAttribute("adminUsername", getLoggedInUsername());
        if (!model.containsAttribute("groupAssignmentDto")) {
            model.addAttribute("groupAssignmentDto", new GroupAssignmentDto());
        }
        model.addAttribute("availableStudents", unassignedStudents);
        model.addAttribute("availableLecturers", managedLecturers);
        model.addAttribute("allGroups", managedGroups);
        model.addAttribute("allStudents", managedStudents);
        model.addAttribute("studentGroupMap", adminService.getStudentGroupMapForActiveCourse(managedStudents));

        if (!model.containsAttribute("randomizationInput")) {
            model.addAttribute("randomizationInput", new RandomizationInputDto());
        }

        model.addAttribute("availableStudentsCount", unassignedStudents.size());

        return "group_assignment";
    }

    @PostMapping("/group-assignment")
    public String createAndAssignGroup(
            @Valid @ModelAttribute("groupAssignmentDto") GroupAssignmentDto groupAssignmentDto,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.groupAssignmentDto",
                    bindingResult);
            redirectAttributes.addFlashAttribute("groupAssignmentDto", groupAssignmentDto);
            redirectAttributes.addFlashAttribute("error", "Validation failed. Please verify the group details.");
            return "redirect:/admin/group-assignment";
        }

        if (groupAssignmentDto.getSelectedStudentIds() != null && !groupAssignmentDto.getSelectedStudentIds().isEmpty()) {
            boolean hasUnauthorizedStudents = groupAssignmentDto.getSelectedStudentIds().stream()
                    .map(adminService::findStudentById)
                    .anyMatch(studentOpt -> studentOpt.isEmpty() || !ownsStudent(studentOpt.get()));
            if (hasUnauthorizedStudents) {
                redirectAttributes.addFlashAttribute("error", "Cannot assign students from another admin's course.");
                return "redirect:/admin/group-assignment";
            }
        }

        if (groupAssignmentDto.getAcademicSupervisorId() != null) {
            Optional<Lecturer> lecturerOpt = adminService
                    .findLecturerById(groupAssignmentDto.getAcademicSupervisorId());
            if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
                redirectAttributes.addFlashAttribute("error",
                        "Cannot assign an academic supervisor outside your managed courses.");
                return "redirect:/admin/group-assignment";
            }
        }

        if (groupAssignmentDto.getIndustrialSupervisorId() != null) {
            Optional<Lecturer> lecturerOpt = adminService
                    .findLecturerById(groupAssignmentDto.getIndustrialSupervisorId());
            if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
                redirectAttributes.addFlashAttribute("error",
                        "Cannot assign an industrial supervisor outside your managed courses.");
                return "redirect:/admin/group-assignment";
            }
        }

        try {
            adminService.assignStudentsToNewGroup(groupAssignmentDto);
            redirectAttributes.addFlashAttribute("success", "Group created and assigned successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error creating group: " + e.getMessage());
        }
        return "redirect:/admin/group-assignment";
    }

    @GetMapping("/group/edit/{groupId}")
    public String editGroupPage(@PathVariable("groupId") Long groupId, Model model,
            RedirectAttributes redirectAttributes) {
        Optional<Group> groupOpt = adminService.findGroupById(groupId);
        if (groupOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Group not found.");
            return "redirect:/admin/group-assignment";
        }

        Group group = groupOpt.get();
        if (!ownsGroup(group)) {
            redirectAttributes.addFlashAttribute("error", "You are not authorized to edit this group.");
            return "redirect:/admin/group-assignment";
        }

        GroupAssignmentDto dto = new GroupAssignmentDto();
        dto.setGroupName(group.getGroupName());

        if (group.getAcademicSupervisor() != null) {
            dto.setAcademicSupervisorId(group.getAcademicSupervisor().getId());
        }
        if (group.getIndustrialSupervisor() != null) {
            dto.setIndustrialSupervisorId(group.getIndustrialSupervisor().getId());
        }

        model.addAttribute("group", group);
        model.addAttribute("groupAssignmentDto", dto);
        model.addAttribute("studentsInGroup", adminService.getStudentsByGroup(group));
        model.addAttribute("availableStudents", adminService.getStudentsWithoutGroup());
        model.addAttribute("availableLecturers", adminService.getAllLecturers());
        model.addAttribute("adminUsername", getLoggedInUsername());

        return "edit_group";
    }

    @PostMapping("/group/edit/{groupId}")
    public String updateGroup(@PathVariable("groupId") Long groupId,
            @Valid @ModelAttribute("groupAssignmentDto") GroupAssignmentDto dto,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.groupAssignmentDto",
                    bindingResult);
            redirectAttributes.addFlashAttribute("groupAssignmentDto", dto);
            redirectAttributes.addFlashAttribute("error", "Validation failed. Please verify the group details.");
            return "redirect:/admin/group/edit/" + groupId;
        }

        try {
            Optional<Group> groupOpt = adminService.findGroupById(groupId);
            if (groupOpt.isEmpty() || !ownsGroup(groupOpt.get())) {
                redirectAttributes.addFlashAttribute("error", "You are not authorized to update this group.");
                return "redirect:/admin/group-assignment";
            }

            if (dto.getSelectedStudentIds() != null) {
                boolean hasUnauthorizedStudents = dto.getSelectedStudentIds().stream()
                        .map(adminService::findStudentById)
                        .anyMatch(studentOpt -> studentOpt.isEmpty() || !ownsStudent(studentOpt.get()));
                if (hasUnauthorizedStudents) {
                    redirectAttributes.addFlashAttribute("error", "Cannot add students from another admin's course.");
                    return "redirect:/admin/group/edit/" + groupId;
                }
            }

            if (dto.getAcademicSupervisorId() != null) {
                Optional<Lecturer> lecturerOpt = adminService.findLecturerById(dto.getAcademicSupervisorId());
                if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
                    redirectAttributes.addFlashAttribute("error",
                            "Academic supervisor is outside your managed courses.");
                    return "redirect:/admin/group/edit/" + groupId;
                }
            }

            if (dto.getIndustrialSupervisorId() != null) {
                Optional<Lecturer> lecturerOpt = adminService.findLecturerById(dto.getIndustrialSupervisorId());
                if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
                    redirectAttributes.addFlashAttribute("error",
                            "Industrial supervisor is outside your managed courses.");
                    return "redirect:/admin/group/edit/" + groupId;
                }
            }

            adminService.updateGroup(groupId, dto);
            redirectAttributes.addFlashAttribute("success", "Group updated successfully!");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", "Error updating group: " + e.getMessage());
        }

        return "redirect:/admin/group/edit/" + groupId;
    }

    @PostMapping("/group/remove-student/{studentId}")
    public String removeStudentFromGroup(@PathVariable("studentId") Long studentId,
            RedirectAttributes redirectAttributes) {
        Optional<Student> studentOpt = adminService.findStudentById(studentId);
        if (studentOpt.isEmpty() || !ownsStudent(studentOpt.get())) {
            redirectAttributes.addFlashAttribute("error", "You are not authorized to modify this student.");
            return "redirect:/admin/group-assignment";
        }

        Long groupId = studentOpt
                .map(Student::getGroup)
                .map(Group::getId)
                .orElse(null);

        if (groupId == null) {
            redirectAttributes.addFlashAttribute("warning", "Student was not in a group or not found.");
            return "redirect:/admin/group-assignment";
        }

        adminService.removeStudentFromGroup(studentId);
        redirectAttributes.addFlashAttribute("success", "Student successfully removed from the group.");

        return "redirect:/admin/group/edit/" + groupId;
    }

    @PostMapping("/group/delete/{groupId}")
    public String deleteGroup(@PathVariable("groupId") Long groupId, RedirectAttributes redirectAttributes) {
        try {
            Optional<Group> groupOpt = adminService.findGroupById(groupId);
            if (groupOpt.isEmpty() || !ownsGroup(groupOpt.get())) {
                redirectAttributes.addFlashAttribute("error", "You are not authorized to delete this group.");
                return "redirect:/admin/group-assignment";
            }
            adminService.deleteGroupById(groupId);
            redirectAttributes.addFlashAttribute("success",
                    "Group ID " + groupId + " and all associated student assignments cleared successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error deleting group: " + e.getMessage());
        }
        return "redirect:/admin/group-assignment";
    }

    @GetMapping("/manage-users")
    public String manageUsers(Model model) {
        model.addAttribute("adminUsername", getLoggedInUsername());
        return "manage_users";
    }

    @GetMapping("/manage-courses")
    public String manageCourses(Model model) {
        List<Course> uniqueManagedCourses = getManagedCoursesForCurrentAdmin().stream()
                .filter(course -> course != null && course.getId() != null)
                .collect(Collectors.toMap(
                        Course::getId,
                        Function.identity(),
                        (existing, duplicate) -> existing,
                        LinkedHashMap::new))
                .values()
                .stream()
                .collect(Collectors.toList());

        List<Course> creatorOwnedCourses = uniqueManagedCourses.stream()
                .filter(this::isCourseCreatedByCurrentAdmin)
                .collect(Collectors.toList());

        Map<Long, Course> managedCourseById = uniqueManagedCourses.stream()
                .collect(Collectors.toMap(Course::getId, Function.identity()));

        Map<Long, List<String>> courseCoAdminsMap = new LinkedHashMap<>();
        uniqueManagedCourses.forEach(course -> courseCoAdminsMap.put(course.getId(), new ArrayList<>()));

        List<Lecturer> allAdminLecturers = superAdminService.getAllAdminLecturers();
        Map<Long, List<Course>> adminManagedCoursesMap = superAdminService.getAdminManagedCoursesMap(allAdminLecturers);

        for (Lecturer adminLecturer : allAdminLecturers) {
            if (adminLecturer == null || adminLecturer.getId() == null) {
                continue;
            }

            String coAdminLabel;
            if (adminLecturer.getUsername() != null && !adminLecturer.getUsername().isBlank()) {
                coAdminLabel = adminLecturer.getUsername() + " (" + adminLecturer.getEmail() + ")";
            } else {
                coAdminLabel = adminLecturer.getEmail();
            }

            List<Course> managedByAdmin = adminManagedCoursesMap.getOrDefault(adminLecturer.getId(), List.of());
            for (Course managedCourse : managedByAdmin) {
                if (managedCourse == null || managedCourse.getId() == null) {
                    continue;
                }

                Course course = managedCourseById.get(managedCourse.getId());
                if (course == null) {
                    continue;
                }

                if (course.getCreatedBy() != null
                        && course.getCreatedBy().getId() != null
                        && course.getCreatedBy().getId().equals(adminLecturer.getId())) {
                    continue;
                }

                List<String> coAdmins = courseCoAdminsMap.get(course.getId());
                if (coAdmins != null && !coAdmins.contains(coAdminLabel)) {
                    coAdmins.add(coAdminLabel);
                }
            }
        }

        model.addAttribute("courses", uniqueManagedCourses);
        model.addAttribute("creatorOwnedCourses", creatorOwnedCourses);
        model.addAttribute("courseCoAdminsMap", courseCoAdminsMap);
        model.addAttribute("creatableInviteCourseIds", creatorOwnedCourses.stream()
                .map(Course::getId)
                .collect(Collectors.toSet()));
        model.addAttribute("newCourse", new Course());
        model.addAttribute("adminUsername", getLoggedInUsername());
        return "admin_manage_courses";
    }

    @PostMapping("/courses/invite-admin")
    public String inviteExistingAdminToCourse(
            @RequestParam("courseId") Long courseId,
            @RequestParam("adminEmail") String adminEmail,
            RedirectAttributes redirectAttributes) {
        try {
            if (!isManagedCourseId(courseId)) {
                redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to manage this course.");
                return "redirect:/admin/manage-courses";
            }

            superAdminService.inviteExistingAdminToCreatedCourse(getLoggedInUsername(), adminEmail, courseId);
            redirectAttributes.addFlashAttribute("successMessage", "Admin invited successfully to this course.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error inviting admin: " + e.getMessage());
        }
        return "redirect:/admin/manage-courses";
    }

    @PostMapping("/courses/add")
    public String addCourse(
            @Valid @ModelAttribute("newCourse") Course course,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.newCourse",
                    bindingResult);
            redirectAttributes.addFlashAttribute("newCourse", course);
            redirectAttributes.addFlashAttribute("errorMessage", "Validation failed. Please check the course fields.");
            return "redirect:/admin/manage-courses";
        }

        try {
            String username = getLoggedInUsername();
            // The ensureAdminAssignable method was removed. We now find the lecturer record
            // directly.
            Lecturer lecturer = superAdminService.resolveLecturerByIdentity(username)
                    .orElseThrow(() -> new IllegalStateException(
                            "Could not find a lecturer profile for the current admin."));
            course.setCreatedBy(lecturer);

            Course savedCourse = superAdminService.saveCourse(course);

            // Auto-assign admin to the course they created
            superAdminService.assignAdminToCourse(lecturer.getId(), savedCourse.getId());

            redirectAttributes.addFlashAttribute("successMessage", "Course added successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error adding course: " + e.getMessage());
        }
        return "redirect:/admin/manage-courses";
    }

    @GetMapping("/courses/edit/{id}")
    public String editCourse(@PathVariable("id") Long id, Model model, RedirectAttributes redirectAttributes) {
        return superAdminService.getCourseById(id).map(course -> {
            if (!isManagedCourseId(course.getId())) {
                redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to edit this course.");
                return "redirect:/admin/manage-courses";
            }
            if (!isCourseCreatedByCurrentAdmin(course)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Only the admin who created this course can edit it.");
                return "redirect:/admin/manage-courses";
            }
            model.addAttribute("course", course);
            model.addAttribute("adminUsername", getLoggedInUsername());
            return "admin_edit_course";
        }).orElseGet(() -> {
            redirectAttributes.addFlashAttribute("errorMessage", "Course not found.");
            return "redirect:/admin/manage-courses";
        });
    }

    @PostMapping("/courses/update")
    public String updateCourse(
            @Valid @ModelAttribute("course") Course course,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.course", bindingResult);
            redirectAttributes.addFlashAttribute("course", course);
            redirectAttributes.addFlashAttribute("errorMessage", "Validation failed for course update.");
            return "redirect:/admin/courses/edit/" + course.getId();
        }
        try {
            Course existing = course.getId() == null ? null : superAdminService.getCourseById(course.getId()).orElse(null);
            if (existing == null || !isManagedCourseId(existing.getId())) {
                redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to update this course.");
                return "redirect:/admin/manage-courses";
            }
            if (!isCourseCreatedByCurrentAdmin(existing)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Only the admin who created this course can change it.");
                return "redirect:/admin/manage-courses";
            }
            // Change only what the form edits, on the stored course: saving the bound form would blank the creator.
            if (!isPercentage(course.getPassMark()) || !isPercentage(course.getCloTargetPercent())) {
                redirectAttributes.addFlashAttribute("errorMessage", "The pass mark and the learning outcome target must be between 0 and 100.");
                return "redirect:/admin/courses/edit/" + course.getId();
            }
            existing.setCourseName(course.getCourseName());
            existing.setCourseCode(course.getCourseCode());
            existing.setDescription(course.getDescription());
            existing.setPassMark(course.getPassMark());
            existing.setCloTargetPercent(course.getCloTargetPercent());
            superAdminService.saveCourse(existing);
            redirectAttributes.addFlashAttribute("successMessage", "Course updated successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error updating course: " + e.getMessage());
        }
        return "redirect:/admin/manage-courses";
    }

    /**
     * Sets the learning outcome (CLO) target of the active course from the Course Analytics page, so the admin can change it
     * where the outcome results are read. It is the same course setting Manage Courses edits, with the same rules: a number from
     * 0 to 100, changed only by the admin who created the course, and nothing else about the course is touched.
     */
    @PostMapping("/course-analytics/clo-target")
    public String setCloTarget(@RequestParam(value = "cloTarget", required = false) Double cloTarget,
                               @RequestParam(value = "groupId", required = false) Long groupId,
                               @RequestParam(value = "assessmentIds", required = false) List<Long> assessmentIds,
                               RedirectAttributes redirectAttributes) {
        String back = courseAnalyticsUrl(groupId, assessmentIds);
        Course active = courseScopeService.getActiveCourseForCurrentUser();
        if (active == null || active.getId() == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Select an active course first.");
            return "redirect:" + back;
        }
        if (cloTarget == null || cloTarget.isNaN() || cloTarget < 0 || cloTarget > 100) {
            redirectAttributes.addFlashAttribute("errorMessage", "The learning outcome target must be a number between 0 and 100.");
            return "redirect:" + back;
        }
        Course existing = superAdminService.getCourseById(active.getId()).orElse(null);
        if (existing == null || !isManagedCourseId(existing.getId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to update this course.");
            return "redirect:" + back;
        }
        if (!isCourseCreatedByCurrentAdmin(existing)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the admin who created this course can change its targets.");
            return "redirect:" + back;
        }
        existing.setCloTargetPercent(cloTarget);
        superAdminService.saveCourse(existing);
        redirectAttributes.addFlashAttribute("successMessage",
                "Learning outcome target set to " + (cloTarget == Math.rint(cloTarget) ? String.valueOf(cloTarget.longValue()) : String.valueOf(cloTarget))
                        + "% for this course.");
        return "redirect:" + back;
    }

    private static String courseAnalyticsUrl(Long groupId, List<Long> assessmentIds) {
        StringBuilder url = new StringBuilder("/admin/data-views/course-analytics");
        char separator = '?';
        if (groupId != null) {
            url.append(separator).append("groupId=").append(groupId);
            separator = '&';
        }
        if (assessmentIds != null) {
            for (Long id : assessmentIds) {
                if (id != null) {
                    url.append(separator).append("assessmentIds=").append(id);
                    separator = '&';
                }
            }
        }
        return url.toString();
    }

    private static boolean isPercentage(Double value) {
        return value == null || (!value.isNaN() && value >= 0 && value <= 100);
    }

    @PostMapping("/courses/delete/{id}")
    public String deleteCourse(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            Course existing = superAdminService.getCourseById(id).orElse(null);
            if (existing == null || !isManagedCourseId(id)) {
                redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to delete this course.");
                return "redirect:/admin/manage-courses";
            }
            if (!isCourseCreatedByCurrentAdmin(existing)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Only the admin who created this course can delete it.");
                return "redirect:/admin/manage-courses";
            }
            superAdminService.deleteCourse(id);
            redirectAttributes.addFlashAttribute("successMessage", "Course deleted successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error deleting course: " + e.getMessage());
        }
        return "redirect:/admin/manage-courses";
    }

    @GetMapping("/courses/check-code")
    @ResponseBody
    public Map<String, Boolean> checkCourseCode(
            @RequestParam("courseCode") String courseCode,
            @RequestParam(value = "excludeId", required = false) Long excludeId) {
        boolean exists = false;
        if (courseCode != null && !courseCode.isBlank()) {
            Optional<Course> existing = superAdminService.getCourseByCode(courseCode.trim());
            if (existing.isPresent()) {
                if (excludeId == null || !existing.get().getId().equals(excludeId)) {
                    exists = true;
                }
            }
        }
        return Collections.singletonMap("exists", exists);
    }

    @GetMapping("/manage-students")
    public String manageStudents(Model model, @ModelAttribute("student") Student student) {
        List<Student> students = adminService.getAllStudents();
        model.addAttribute("students", students);
        model.addAttribute("pendingWelcomeEmails", students.stream().filter(AdminService::isAwaitingWelcomeEmail).toList());
        model.addAttribute("unactivatedIds", students.stream().filter(AdminService::isUnactivated)
                .map(Student::getId).collect(java.util.stream.Collectors.toSet()));

        if (student == null || student.getId() == null &&
                (student.getEmail() == null || student.getEmail().isEmpty())) {
            model.addAttribute("student", new Student());
        } else {
            model.addAttribute("student", student);
        }

        model.addAttribute("adminUsername", getLoggedInUsername());
        return "manage_students";
    }

    @PostMapping("/manage-students")
    public String saveStudent(
            @Valid @ModelAttribute("student") Student student,
            BindingResult bindingResult,
            @RequestParam(value = "confirmDuplicate", defaultValue = "false") boolean confirmDuplicate,
            RedirectAttributes redirectAttributes,
            HttpServletRequest request) {

        if (bindingResult.hasErrors()) {
            boolean hasRealErrors = bindingResult.getFieldErrors().stream().anyMatch(error -> {
                String field = error.getField();
                return !("username".equals(field) || "password".equals(field) || "course".equals(field)
                        || "isTempPassword".equals(field));
            });

            if (hasRealErrors) {
                redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.student",
                        bindingResult);
                redirectAttributes.addFlashAttribute("student", student);
                redirectAttributes.addFlashAttribute("errorMessage",
                        "Validation failed. Please check the student fields.");
                return "redirect:/admin/manage-students";
            }
        }
        try {
            boolean isUpdate = (student.getId() != null);
            Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();

            if (activeCourseId == null) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "No active course selected. Please assign a course first.");
                return "redirect:/admin/manage-students";
            }

            if (isUpdate) {
                Optional<Student> existingStudentOpt = adminService.findStudentById(student.getId());
                if (existingStudentOpt.isEmpty() || !ownsStudent(existingStudentOpt.get())) {
                    redirectAttributes.addFlashAttribute("errorMessage",
                            "You are not authorized to update this student.");
                    return "redirect:/admin/manage-students";
                }

                Student existingStudent = existingStudentOpt.get();
                boolean detailsChanged = !java.util.Objects.equals(existingStudent.getEmail(), student.getEmail() == null ? null : student.getEmail().trim().toLowerCase())
                        || !java.util.Objects.equals(existingStudent.getUsername(), student.getUsername());
                if (detailsChanged && adminService.studentBelongsToOtherCourses(existingStudent)) {
                    redirectAttributes.addFlashAttribute("errorMessage",
                            "This student is also in other courses, so their name and email cannot be changed here. They can update their own profile.");
                    return "redirect:/admin/manage-students";
                }
                existingStudent.setEmail(student.getEmail());
                existingStudent.setUsername(student.getUsername());
                // Merge the form object into the fetched entity to prevent overwriting other
                // fields with null
                student = existingStudent;
            } else {
                // Phase 4: Mutation Guarding - Force new students into the active course,
                // ignoring any payload manipulation
                student.setCourse(courseScopeService.getActiveCourseForCurrentUser());
                // The form only supplies an email and a name. Anything else a crafted request carries (a group in another
                // course, a password, a reset token) is dropped.
                student.setGroup(null);
                student.setPassword(null);
                student.setResetPasswordToken(null);
                student.setResetPasswordTokenExpiry(null);
                student.setWelcomeEmailSentAt(null);
            }

            if (!confirmDuplicate) {
                String duplicateMessage = adminService.checkStudentEmailDuplicate(
                        student.getEmail(),
                        student.getId());

                if (duplicateMessage != null) {
                    redirectAttributes.addFlashAttribute("student", student);
                    redirectAttributes.addFlashAttribute("duplicateWarning", duplicateMessage);
                    redirectAttributes.addFlashAttribute("isDuplicate", true);
                    return "redirect:/admin/manage-students";
                }
            }

            Optional<Student> alreadyRegistered = isUpdate
                    ? Optional.empty()
                    : adminService.findExistingStudent(student.getEmail(), student.getUsername());
            boolean emailSent = adminService.saveStudent(student, request);

            if (isUpdate) {
                redirectAttributes.addFlashAttribute("successMessage", "Student updated successfully!");
            } else if (alreadyRegistered.isPresent()) {
                redirectAttributes.addFlashAttribute("successMessage", existingUserAddedMessage(alreadyRegistered.get().getUsername(), "student"));
            } else if (emailSent) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Student created successfully! Welcome email sent.");
            } else {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Student created successfully, but the welcome email could not be sent.");
            }
        } catch (DataIntegrityViolationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error: Email already exists.");
        }
        return "redirect:/admin/manage-students";
    }

    @GetMapping("/manage-lecturers")
    public String manageLecturers(Model model, @ModelAttribute("lecturer") Lecturer lecturer) {
        List<Lecturer> lecturers = adminService.getAllLecturers();
        model.addAttribute("lecturers", lecturers);
        model.addAttribute("pendingWelcomeEmails", lecturers.stream().filter(AdminService::isAwaitingWelcomeEmail).toList());
        model.addAttribute("unactivatedIds", lecturers.stream().filter(AdminService::isUnactivated)
                .map(Lecturer::getId).collect(java.util.stream.Collectors.toSet()));

        if (lecturer == null || lecturer.getId() == null &&
                (lecturer.getEmail() == null || lecturer.getEmail().isEmpty())) {
            model.addAttribute("lecturer", new Lecturer());
        } else {
            model.addAttribute("lecturer", lecturer);
        }

        model.addAttribute("adminUsername", getLoggedInUsername());
        return "manage_lecturers";
    }

    @PostMapping("/manage-lecturers")
    public String saveLecturer(
            @Valid @ModelAttribute("lecturer") Lecturer lecturer,
            BindingResult bindingResult,
            @RequestParam(value = "confirmDuplicate", defaultValue = "false") boolean confirmDuplicate,
            RedirectAttributes redirectAttributes,
            HttpServletRequest request) {

        if (bindingResult.hasErrors()) {
            boolean hasRealErrors = bindingResult.getFieldErrors().stream().anyMatch(error -> {
                String field = error.getField();
                return !("username".equals(field) || "password".equals(field) || "course".equals(field)
                        || "isTempPassword".equals(field));
            });

            if (hasRealErrors) {
                redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.lecturer",
                        bindingResult);
                redirectAttributes.addFlashAttribute("lecturer", lecturer);
                redirectAttributes.addFlashAttribute("errorMessage",
                        "Validation failed. Please check the lecturer fields.");
                return "redirect:/admin/manage-lecturers";
            }
        }
        try {
            boolean isUpdate = (lecturer.getId() != null);
            Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();

            if (activeCourseId == null) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "No active course selected. Please assign a course first.");
                return "redirect:/admin/manage-lecturers";
            }

            if (!isUpdate) {
                // The form only supplies an email and a name. A role or password in the request is dropped, so a form
                // cannot create an admin account or choose its own credentials.
                lecturer.setRoles(null);
                lecturer.setPassword(null);
                lecturer.setResetPasswordToken(null);
                lecturer.setResetPasswordTokenExpiry(null);
                lecturer.setWelcomeEmailSentAt(null);
            }

            if (isUpdate) {
                Optional<Lecturer> existingLecturerOpt = adminService.findLecturerById(lecturer.getId());
                if (existingLecturerOpt.isEmpty() || !ownsLecturer(existingLecturerOpt.get())) {
                    redirectAttributes.addFlashAttribute("errorMessage",
                            "You are not authorized to update this lecturer.");
                    return "redirect:/admin/manage-lecturers";
                }

                Lecturer existingLecturer = existingLecturerOpt.get();
                boolean detailsChanged = !java.util.Objects.equals(existingLecturer.getEmail(), lecturer.getEmail() == null ? null : lecturer.getEmail().trim().toLowerCase())
                        || !java.util.Objects.equals(existingLecturer.getUsername(), lecturer.getUsername());
                if (detailsChanged && adminService.lecturerBelongsToOtherCourses(existingLecturer)) {
                    redirectAttributes.addFlashAttribute("errorMessage",
                            "This assessor also works in other courses, so their name and email cannot be changed here. They can update their own profile.");
                    return "redirect:/admin/manage-lecturers";
                }
                existingLecturer.setEmail(lecturer.getEmail());
                existingLecturer.setUsername(lecturer.getUsername());
                // Merge the form object into the fetched entity to prevent overwriting other
                // fields with null
                lecturer = existingLecturer;
            } else {
                // Phase 4: Mutation Guarding - Force new lecturers into the active course
                lecturer.setCourse(courseScopeService.getActiveCourseForCurrentUser());
            }

            if (!confirmDuplicate) {
                String duplicateMessage = adminService.checkLecturerEmailDuplicate(
                        lecturer.getEmail(),
                        lecturer.getId());

                if (duplicateMessage != null) {
                    redirectAttributes.addFlashAttribute("lecturer", lecturer);
                    redirectAttributes.addFlashAttribute("duplicateWarning", duplicateMessage);
                    redirectAttributes.addFlashAttribute("isDuplicate", true);
                    return "redirect:/admin/manage-lecturers";
                }
            }

            // If the lecturer has an admin role, ensure they exist in the admin table too.
            if (lecturer.getRoles() != null && lecturer.getRoles().contains("ROLE_ADMIN")) {
                // This method will find an existing admin or create a new one if not present.
                adminService.ensureAdminUserExists(lecturer);
            }

            Optional<Lecturer> alreadyRegistered = isUpdate
                    ? Optional.empty()
                    : adminService.findExistingLecturer(lecturer.getEmail());
            boolean emailSent = adminService.saveLecturer(lecturer, request);

            if (isUpdate) {
                redirectAttributes.addFlashAttribute("successMessage", "Lecturer updated successfully!");
            } else if (alreadyRegistered.isPresent()) {
                redirectAttributes.addFlashAttribute("successMessage", existingUserAddedMessage(alreadyRegistered.get().getUsername(), "assessor"));
            } else if (emailSent) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Lecturer created successfully! Welcome email sent.");
            } else {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Lecturer created successfully, but the welcome email could not be sent.");
            }
        } catch (DataIntegrityViolationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error: Email already exists.");
        }
        return "redirect:/admin/manage-lecturers";
    }

    private static String existingUserAddedMessage(String name, String kind) {
        String who = name == null || name.isBlank() ? "This " + kind : name;
        return who + " already had an account, so they were added to this course. No new account or welcome email was created.";
    }

    /** Hints while typing: existing accounts that look like the person being added (3+ characters, at most 5). */
    @GetMapping("/users/suggestions")
    @ResponseBody
    public ResponseEntity<List<AdminService.UserSuggestion>> suggestExistingUsers(
            @RequestParam("type") String type,
            @RequestParam("q") String query) {
        List<AdminService.UserSuggestion> found;
        if ("student".equalsIgnoreCase(type)) {
            found = adminService.suggestStudents(query);
        } else if ("lecturer".equalsIgnoreCase(type)) {
            found = adminService.suggestLecturers(query);
        } else {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(found);
    }

    @PostMapping("/manage-students/add-existing")
    public String addExistingStudent(@RequestParam("studentId") Long studentId, RedirectAttributes redirectAttributes) {
        try {
            Student student = adminService.enrollExistingStudent(studentId);
            redirectAttributes.addFlashAttribute("successMessage",
                    existingUserAddedMessage(student.getUsername(), "student"));
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/manage-students";
    }

    @PostMapping("/manage-lecturers/add-existing")
    public String addExistingLecturer(@RequestParam("lecturerId") Long lecturerId, RedirectAttributes redirectAttributes) {
        try {
            Lecturer lecturer = adminService.enrollExistingLecturer(lecturerId);
            redirectAttributes.addFlashAttribute("successMessage",
                    existingUserAddedMessage(lecturer.getUsername(), "assessor"));
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/manage-lecturers";
    }

    @PostMapping("/delete-student/{id}")
    public String deleteStudent(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            Optional<Student> studentOpt = adminService.findStudentById(id);
            if (studentOpt.isEmpty() || !ownsStudent(studentOpt.get())) {
                redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to delete this student.");
                return "redirect:/admin/manage-students";
            }
            adminService.deleteStudentById(id);
            redirectAttributes.addFlashAttribute("successMessage", "Student deleted successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error deleting student: " + e.getMessage());
        }
        return "redirect:/admin/manage-students";
    }

    @PostMapping("/delete-lecturer/{id}")
    public String deleteLecturer(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            Optional<Lecturer> lecturerOpt = adminService.findLecturerById(id);
            if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
                redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to delete this lecturer.");
                return "redirect:/admin/manage-lecturers";
            }
            adminService.deleteLecturerById(id);
            redirectAttributes.addFlashAttribute("successMessage", "Lecturer deleted successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error deleting lecturer: " + e.getMessage());
        }
        return "redirect:/admin/manage-lecturers";
    }

    @GetMapping("/edit-student/{id}")
    public String editStudent(@PathVariable("id") Long id, Model model, RedirectAttributes redirectAttributes) {
        Optional<Student> studentOpt = adminService.findStudentById(id);
        if (studentOpt.isEmpty() || !ownsStudent(studentOpt.get())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to edit this student.");
            return "redirect:/admin/manage-students";
        }
        model.addAttribute("student", studentOpt.get());
        model.addAttribute("students", adminService.getAllStudents());
        model.addAttribute("adminUsername", getLoggedInUsername());
        return "manage_students";
    }

    @GetMapping("/edit-lecturer/{id}")
    public String editLecturer(@PathVariable("id") Long id, Model model, RedirectAttributes redirectAttributes) {
        Optional<Lecturer> lecturerOpt = adminService.findLecturerById(id);
        if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to edit this lecturer.");
            return "redirect:/admin/manage-lecturers";
        }
        model.addAttribute("lecturer", lecturerOpt.get());
        model.addAttribute("lecturers", adminService.getAllLecturers());
        model.addAttribute("adminUsername", getLoggedInUsername());
        return "manage_lecturers";
    }

    @GetMapping("/group-assignment/randomize")
    public String showRandomizeForm(Model model) {
        int availableStudentsCount = adminService.getStudentsWithoutGroup().size();
        model.addAttribute("adminUsername", getLoggedInUsername());
        model.addAttribute("randomizationInput", new RandomizationInputDto());
        model.addAttribute("availableStudentsCount", availableStudentsCount);

        return "randomize_groups_input";
    }

    @PostMapping("/group-assignment/randomize/preview")
    public String previewRandomGroups(
            @Valid @ModelAttribute("randomizationInput") RandomizationInputDto randomizationInput,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.randomizationInput",
                    bindingResult);
            redirectAttributes.addFlashAttribute("randomizationInput", randomizationInput);
            redirectAttributes.addFlashAttribute("error",
                    "Validation failed. Please verify the number of students per group.");
            return "redirect:/admin/group-assignment";
        }

        int maxStudents = randomizationInput.getMaxStudentsPerGroup();
        List<Student> unassignedStudents = adminService.getStudentsWithoutGroup();
        long availableStudentsCount = unassignedStudents.size();

        if (maxStudents < 1) {
            redirectAttributes.addFlashAttribute("error", "Cannot randomize: the max group size is invalid.");
            return "redirect:/admin/group-assignment";
        }

        if (unassignedStudents.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "No students are currently unassigned.");
            return "redirect:/admin/group-assignment";
        }

        Collections.shuffle(unassignedStudents);

        int actualGroupSize = Math.min(maxStudents, unassignedStudents.size());

        GroupAssignmentDto singleRandomGroup = new GroupAssignmentDto();
        String uniqueId = java.util.UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        singleRandomGroup.setGroupName("Random Group " + uniqueId + " (Size: " + actualGroupSize + ")");

        List<Long> studentIds = unassignedStudents.subList(0, actualGroupSize).stream()
                .map(Student::getId)
                .collect(Collectors.toList());

        singleRandomGroup.setSelectedStudentIds(studentIds);

        Map<Long, Student> studentLookupMap = adminService.getAllStudents().stream()
                .collect(Collectors.toMap(Student::getId, Function.identity(), (existing, replacement) -> existing));

        // Add the comma-separated string for easier template processing
        String selectedStudentIdsStr = studentIds.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));

        List<Student> studentsInGroup = new ArrayList<>(unassignedStudents.subList(0, actualGroupSize));
        List<Student> remainingUnassigned = new ArrayList<>(
                unassignedStudents.subList(actualGroupSize, unassignedStudents.size()));

        model.addAttribute("randomGroupPreview", singleRandomGroup);
        model.addAttribute("selectedStudentIdsStr", selectedStudentIdsStr);
        model.addAttribute("availableStudentsCount", availableStudentsCount);
        model.addAttribute("maxStudentsPerGroup", maxStudents);
        model.addAttribute("actualGroupSize", actualGroupSize);
        model.addAttribute("remainingStudents", availableStudentsCount - actualGroupSize);
        model.addAttribute("studentLookupMap", studentLookupMap);
        model.addAttribute("availableStudentsForAdd", remainingUnassigned);
        model.addAttribute("availableStudents", remainingUnassigned);
        model.addAttribute("studentsInGroup", studentsInGroup);
        model.addAttribute("availableLecturers", adminService.getAllLecturers());
        model.addAttribute("adminUsername", getLoggedInUsername());

        return "group_assignment_preview";
    }

    @PostMapping("/group-assignment/randomize/create")
    public String createRandomGroups(
            @ModelAttribute("randomGroupPreview") GroupAssignmentDto groupToCreate,
            RedirectAttributes redirectAttributes) {

        // Phase 4: Mutation Guarding - Prevent cross-course student relationship
        // hijacking via payload
        if (groupToCreate.getSelectedStudentIds() != null) {
            boolean hasUnauthorizedStudents = groupToCreate.getSelectedStudentIds().stream()
                    .map(adminService::findStudentById)
                    .anyMatch(studentOpt -> studentOpt.isEmpty() || !ownsStudent(studentOpt.get()));
            if (hasUnauthorizedStudents) {
                redirectAttributes.addFlashAttribute("error",
                        "Security validation failed: Cannot assign students from another admin's course.");
                return "redirect:/admin/group-assignment";
            }
        }

        if (groupToCreate.getAcademicSupervisorId() != null) {
            Optional<Lecturer> lecturerOpt = adminService.findLecturerById(groupToCreate.getAcademicSupervisorId());
            if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
                redirectAttributes.addFlashAttribute("error",
                        "Security validation failed: Academic supervisor is outside your active course.");
                return "redirect:/admin/group-assignment";
            }
        }

        if (groupToCreate.getIndustrialSupervisorId() != null) {
            Optional<Lecturer> lecturerOpt = adminService.findLecturerById(groupToCreate.getIndustrialSupervisorId());
            if (lecturerOpt.isEmpty() || !ownsLecturer(lecturerOpt.get())) {
                redirectAttributes.addFlashAttribute("error",
                        "Security validation failed: Industrial supervisor is outside your active course.");
                return "redirect:/admin/group-assignment";
            }
        }

        try {
            int count = adminService.createSingleGroupFromRandomization(groupToCreate);
            redirectAttributes.addFlashAttribute("success",
                    "Successfully created and assigned students to **" + count + " new group**.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error creating group: " + e.getMessage());
        }

        return "redirect:/admin/group-assignment";
    }

    @GetMapping("/assessment/assign/{assessmentId}")
    public String showAssessmentAssignationForm(@PathVariable("assessmentId") Long assessmentId, Model model,
            RedirectAttributes redirectAttributes) {

        Optional<Assessment> assessmentOpt = assessmentService.getAssessmentById(assessmentId);

        if (assessmentOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Assessment not found.");
            return "redirect:/rubrics/manage";
        }
        if (!ownsAssessment(assessmentOpt.get())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to assign this assessment.");
            return "redirect:/rubrics/manage";
        }

        AssessmentAssignmentDto dto = new AssessmentAssignmentDto();
        dto.setAssessmentId(assessmentId);
        dto.setTitle(assessmentOpt.get().getTitle() + " - Assignment");
        dto.setOpenType("INSTANT");

        dto.setEndDateOnly(java.time.LocalDate.now());
        dto.setEndTimeOnly(java.time.LocalTime.of(23, 59));

        model.addAttribute("adminUsername", getLoggedInUsername());
        model.addAttribute("assessment", assessmentOpt.get());
        model.addAttribute("assignmentDto", dto);

        return "assign_assessment";
    }

    @PostMapping("/assessment/assign")
    public String assignAssessment(
            @Valid @ModelAttribute("assignmentDto") AssessmentAssignmentDto dto,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.assignmentDto",
                    bindingResult);
            redirectAttributes.addFlashAttribute("assignmentDto", dto);
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Validation failed. Please check the assignment details.");
            return "redirect:/admin/assessment/assign/" + dto.getAssessmentId();
        }

        Optional<Assessment> assessmentOpt = dto.getAssessmentId() == null
                ? Optional.empty()
                : assessmentService.getAssessmentById(dto.getAssessmentId());
        if (assessmentOpt.isEmpty() || !ownsAssessment(assessmentOpt.get())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to assign this assessment.");
            return "redirect:/rubrics/manage";
        }

        dto.setAssessorType("GENERAL");

        if (dto.getAssessmentId() == null || dto.getEndDateOnly() == null || dto.getTitle() == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Missing required fields for assignment. Assessment ID, Title, and End Date are mandatory.");
            return "redirect:/admin/assessment/assign/" + dto.getAssessmentId();
        }

        java.time.LocalTime endTime = dto.getEndTimeOnly() != null ? dto.getEndTimeOnly()
                : java.time.LocalTime.of(23, 59);
        java.util.Date finalEndDate = java.util.Date
                .from(dto.getEndDateOnly().atTime(endTime).atZone(java.time.ZoneId.systemDefault()).toInstant());

        java.util.Date finalOpenDate = null;
        if ("SCHEDULED".equalsIgnoreCase(dto.getOpenType()) && dto.getOpenDateOnly() != null) {
            java.time.LocalTime openTime = dto.getOpenTimeOnly() != null ? dto.getOpenTimeOnly()
                    : java.time.LocalTime.of(0, 0);
            finalOpenDate = java.util.Date
                    .from(dto.getOpenDateOnly().atTime(openTime).atZone(java.time.ZoneId.systemDefault()).toInstant());
        }

        Long courseId = assessmentOpt.get().getCourse() != null ? assessmentOpt.get().getCourse().getId() : null;
        if (courseId == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Assessment must belong to a course before assigning a deadline.");
            return "redirect:/admin/assessment/assign/" + dto.getAssessmentId();
        }

        // Business Logic Validation: Ensure Open Date is before End Date
        if (finalOpenDate != null && finalEndDate != null) {
            if (!finalOpenDate.before(finalEndDate)) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "Business Logic Error: The Open Date must be strictly before the End Date.");
                return "redirect:/admin/assessment/assign/" + dto.getAssessmentId();
            }
        }

        List<Deadline> existingDeadlines = deadlineService.getDeadlinesByAssessmentId(
                dto.getAssessmentId());

        Deadline deadline;

        if (!existingDeadlines.isEmpty()) {
            deadline = existingDeadlines.get(0);

            if (existingDeadlines.size() > 1) {
                for (int i = 1; i < existingDeadlines.size(); i++) {
                    deadlineService.deleteDeadline(existingDeadlines.get(i).getId());
                }
            }
        } else {
            deadline = new Deadline();
            deadline.setAssessmentId(dto.getAssessmentId());
            deadline.setAssessorType(dto.getAssessorType());
        }

        deadline.setCourseId(courseId);

        deadline.setTitle(dto.getTitle());
        deadline.setDate(finalEndDate);

        if ("INSTANT".equalsIgnoreCase(dto.getOpenType())) {
            deadline.setOpenDate(new java.util.Date());
        } else if (finalOpenDate != null) {
            deadline.setOpenDate(finalOpenDate);
        } else {
            deadline.setOpenDate(new java.util.Date());
        }

        try {
            deadlineService.save(deadline);

            String openDateStr = new SimpleDateFormat("yyyy-MM-dd").format(deadline.getOpenDate());
            String action = existingDeadlines.isEmpty() ? "assigned" : "updated";

            redirectAttributes.addFlashAttribute("successMessage",
                    "Assessment " + dto.getTitle() + " " + action + " successfully for " + dto.getAssessorType()
                            + "s. Open Date: " + openDateStr);
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error assigning assessment: " + e.getMessage());
            return "redirect:/admin/assessment/assign/" + dto.getAssessmentId();
        }
        return "redirect:/rubrics/manage";
    }

    @PostMapping("/bulk-delete-students")
    public String bulkDeleteStudents(@RequestParam(name = "ids", required = false) List<Long> ids,
            RedirectAttributes redirectAttributes) {
        if (ids == null || ids.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "No students selected for deletion.");
            return "redirect:/admin/manage-students";
        }

        List<Long> authorizedIds = ids.stream()
                .map(adminService::findStudentById)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .filter(this::ownsStudent)
                .map(Student::getId)
                .collect(Collectors.toList());

        if (authorizedIds.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "No authorized students selected for deletion.");
            return "redirect:/admin/manage-students";
        }

        try {
            adminService.deleteStudentsByIds(authorizedIds);
            redirectAttributes.addFlashAttribute("successMessage", "Selected students deleted successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error deleting students: " + e.getMessage());
        }
        return "redirect:/admin/manage-students";
    }

    @PostMapping("/bulk-delete-lecturers")
    public String bulkDeleteLecturers(@RequestParam(name = "ids", required = false) List<Long> ids,
            RedirectAttributes redirectAttributes) {
        if (ids == null || ids.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "No lecturers selected for deletion.");
            return "redirect:/admin/manage-lecturers";
        }

        List<Long> authorizedIds = ids.stream()
                .map(adminService::findLecturerById)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .filter(this::ownsLecturer)
                .map(Lecturer::getId)
                .collect(Collectors.toList());

        if (authorizedIds.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "No authorized lecturers selected for deletion.");
            return "redirect:/admin/manage-lecturers";
        }

        try {
            adminService.deleteLecturersByIds(authorizedIds);
            redirectAttributes.addFlashAttribute("successMessage", "Selected lecturers deleted successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error deleting lecturers: " + e.getMessage());
        }
        return "redirect:/admin/manage-lecturers";
    }

    @PostMapping("/bulk-add-lecturers")
    public String bulkAddLecturers(
            @RequestParam(name = "emails", required = false) List<String> emails,
            @RequestParam(name = "usernames", required = false) List<String> usernames,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        try {
            int count = adminService.bulkAddLecturers(emails, usernames, request);
            redirectAttributes.addFlashAttribute("successMessage", count + " lecturers successfully added! "
                    + "Welcome emails are being sent in the background; any that fail are listed on this page as having no confirmed welcome email.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Bulk add failed: " + e.getMessage());
        }
        return "redirect:/admin/manage-lecturers";
    }

    @PostMapping("/bulk-add-students")
    public String bulkAddStudents(
            @RequestParam(name = "emails", required = false) List<String> emails,
            @RequestParam(name = "usernames", required = false) List<String> usernames,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        try {
            int count = adminService.bulkAddStudents(emails, usernames, request);
            redirectAttributes.addFlashAttribute("successMessage", count + " students successfully added! "
                    + "Welcome emails are being sent in the background; any that fail are listed on this page as having no confirmed welcome email.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Bulk add failed: " + e.getMessage());
        }
        return "redirect:/admin/manage-students";
    }

    /**
     * Re-invites accounts in the active course that have not set a password yet. With {@code id} only that account is
     * emailed. Without it, {@code scope=pending} (default) emails accounts with no confirmed welcome email and
     * {@code scope=all} emails every account that has not set a password, including ones whose earlier email was
     * accepted by the mail server (for broken links).
     */
    @PostMapping("/welcome-emails/resend")
    public String resendWelcomeEmails(
            @RequestParam("audience") String audience,
            @RequestParam(name = "id", required = false) Long id,
            @RequestParam(name = "scope", defaultValue = "pending") String scope,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        boolean lecturers = "lecturers".equals(audience);
        boolean includeConfirmed = "all".equals(scope);
        try {
            int queued = lecturers
                    ? adminService.resendLecturerWelcomeEmails(id, includeConfirmed, request)
                    : adminService.resendStudentWelcomeEmails(id, includeConfirmed, request);
            if (queued == 0) {
                redirectAttributes.addFlashAttribute("successMessage", id != null
                        ? "That account has already set its password, so no welcome email was sent."
                        : "No accounts are waiting for a welcome email.");
            } else {
                redirectAttributes.addFlashAttribute("successMessage", queued + " welcome email(s) are being sent in the background. "
                        + "Refresh this page in a minute; any that fail stay listed as having no confirmed welcome email.");
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not queue the emails: " + e.getMessage());
        }
        return lecturers ? "redirect:/admin/manage-lecturers" : "redirect:/admin/manage-students";
    }

    @GetMapping("/search-lecturers")
    @ResponseBody
    public List<LecturerOption> searchLecturers(@RequestParam("query") String query) {
        // Never return the Lecturer entity itself: it carries the password hash and reset token.
        return adminService.searchLecturers(query).stream()
                .map(l -> new LecturerOption(l.getId(), l.getEmail(), l.getUsername()))
                .collect(Collectors.toList());
    }

    public record LecturerOption(Long id, String email, String username) {}

}
