package com.capstone.adproject.controller;

import java.security.Principal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import com.capstone.adproject.model.Assessment;
import com.capstone.adproject.model.AssessmentComment;
import com.capstone.adproject.model.AssessmentSubmission;
import com.capstone.adproject.model.Group;
import com.capstone.adproject.model.SubmissionAnnotation;
import com.capstone.adproject.service.AdminService;
import com.capstone.adproject.service.AssessmentSubmissionService;
import com.capstone.adproject.service.CourseScopeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import com.capstone.adproject.model.Course;
import com.capstone.adproject.model.Deadline;
import com.capstone.adproject.model.Mark;
import com.capstone.adproject.model.Rating;
import com.capstone.adproject.model.Rubric;
import com.capstone.adproject.model.Student;
import com.capstone.adproject.model.StudentAssessmentAssignment;
import com.capstone.adproject.model.StudentCourseAssignment;
import com.capstone.adproject.repositories.AssessmentRepository;
import com.capstone.adproject.repositories.CourseRepository;
import com.capstone.adproject.repositories.MarkRepository;
import com.capstone.adproject.repositories.RatingRepository;
import com.capstone.adproject.repositories.RubricRepository;
import com.capstone.adproject.repositories.StudentAssessmentAssignmentRepository;
import com.capstone.adproject.repositories.StudentCourseAssignmentRepository;
import com.capstone.adproject.repositories.StudentRepository;
import com.capstone.adproject.service.AssessmentCommentService;
import com.capstone.adproject.service.AssessmentService;
import com.capstone.adproject.service.DeadlineService;
import com.capstone.adproject.service.MarkService;
import com.capstone.adproject.util.AssessmentOwnership;
import com.capstone.adproject.util.HtmlSanitizerUtil;

@Controller
@RequestMapping("/student")
public class StudentController {
    
    @Autowired
    private AssessmentService assessmentService;
    
    @Autowired
    private DeadlineService deadlineService;
    
    @Autowired
    private StudentRepository studentRepository;
    
    @Autowired
    private AssessmentRepository assessmentRepository;
    
    @Autowired
    private RubricRepository rubricRepository;
    
    @Autowired
    private RatingRepository ratingRepository;
    
    @Autowired
    private MarkService markService;
    
    @Autowired
    private AssessmentCommentService commentService;
    
    @Autowired
    private MarkRepository markRepository;

    @Autowired
    private StudentAssessmentAssignmentRepository studentAssessmentAssignmentRepository;

    @Autowired
    private StudentCourseAssignmentRepository studentCourseAssignmentRepository;

    @Autowired
    private AssessmentSubmissionService assessmentSubmissionService;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired(required = false)
    private AdminService adminService;

    @Autowired(required = false)
    private CourseScopeService courseScopeService;

    private Long resolveCurrentCourseId(Student student) {
        if (student == null) {
            return null;
        }

        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            HttpSession session = request.getSession(false);
            if (session != null) {
                Object attr = session.getAttribute(CourseScopeService.ACTIVE_COURSE_SESSION_KEY);
                if (attr instanceof Number number && isStudentEnrolledInCourse(student, number.longValue())) {
                    return number.longValue();
                }
            }
        }

        if (courseScopeService != null) {
            Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();
            if (activeCourseId != null && isStudentEnrolledInCourse(student, activeCourseId)) {
                return activeCourseId;
            }
        }

        if (student.getCourse() != null && student.getCourse().getId() != null) {
            return student.getCourse().getId();
        }

        if (student.getGroup() != null && student.getGroup().getCourse() != null && student.getGroup().getCourse().getId() != null) {
            return student.getGroup().getCourse().getId();
        }

        if (studentCourseAssignmentRepository != null && student.getId() != null) {
            List<StudentCourseAssignment> assignments = studentCourseAssignmentRepository.findByStudentId(student.getId());
            if (assignments != null) {
                for (StudentCourseAssignment assignment : assignments) {
                    if (assignment != null && assignment.getCourse() != null && assignment.getCourse().getId() != null) {
                        return assignment.getCourse().getId();
                    }
                }
            }
        }

        return null;
    }

    private boolean isStudentEnrolledInCourse(Student student, Long courseId) {
        if (student == null || courseId == null) {
            return false;
        }
        if (isStudentDirectlyEnrolled(student, courseId)) {
            return true;
        }
        if (student.getEmail() != null) {
            try {
                List<Student> matchingStudents = studentRepository.findAllByEmailIgnoreCase(student.getEmail());
                if (matchingStudents != null) {
                    for (Student match : matchingStudents) {
                        if (isStudentDirectlyEnrolled(match, courseId)) {
                            return true;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    private boolean isStudentDirectlyEnrolled(Student student, Long courseId) {
        if (student == null || courseId == null) {
            return false;
        }
        if (student.getCourse() != null && student.getCourse().getId() != null && courseId.equals(student.getCourse().getId())) {
            return true;
        }
        if (student.getGroup() != null && student.getGroup().getCourse() != null && student.getGroup().getCourse().getId() != null
                && courseId.equals(student.getGroup().getCourse().getId())) {
            return true;
        }
        if (student.getId() == null || studentCourseAssignmentRepository == null) {
            return false;
        }
        if (studentCourseAssignmentRepository.existsByStudentIdAndCourseId(student.getId(), courseId)) {
            return true;
        }
        List<StudentCourseAssignment> assignments = studentCourseAssignmentRepository.findByStudentId(student.getId());
        if (assignments != null) {
            for (StudentCourseAssignment assignment : assignments) {
                if (assignment != null && assignment.getCourse() != null && courseId.equals(assignment.getCourse().getId())) {
                    return true;
                }
            }
        }
        return false;
    }

    private Group resolveStudentGroupForCourse(Student student, Long courseId) {
        if (student == null) {
            return null;
        }
        if (courseId == null) {
            return student.getGroup();
        }
        if (adminService != null) {
            Group resolved = adminService.resolveStudentGroupForCourse(student, courseId);
            if (resolved != null) {
                return resolved;
            }
        }
        if (studentCourseAssignmentRepository != null && student.getId() != null) {
            var scaOpt = studentCourseAssignmentRepository.findByStudentIdAndCourseId(student.getId(), courseId);
            if (scaOpt.isPresent()) {
                return scaOpt.get().getGroup();
            }
        }
        if (student.getCourse() != null && courseId.equals(student.getCourse().getId())) {
            return student.getGroup();
        }
        if (student.getGroup() != null && student.getGroup().getCourse() != null && courseId.equals(student.getGroup().getCourse().getId())) {
            return student.getGroup();
        }
        return null;
    }

    private List<Student> getTeamMembersForCourse(Student student, Long courseId) {
        Group courseGroup = resolveStudentGroupForCourse(student, courseId);
        if (courseGroup == null) {
            return List.of();
        }
        List<Student> members = adminService != null
                ? adminService.getStudentsByGroup(courseGroup)
                : studentRepository.findByGroup(courseGroup);
        return sortStudentsAlphabetically(members);
    }

    private Student getCurrentStudent(Principal principal) {
        return getCurrentStudent(principal, null);
    }

    private Student getCurrentStudent(Principal principal, Long preferredCourseId) {
        if (principal == null || principal.getName() == null) {
            throw new RuntimeException("Student not authenticated");
        }
        String emailOrUsername = principal.getName();
        Long activeCourseId = preferredCourseId != null ? preferredCourseId
                : (courseScopeService != null ? courseScopeService.getActiveCourseIdForCurrentUser() : null);
        return CourseScopeService.resolveStudentForCourse(studentRepository, emailOrUsername, activeCourseId)
                .or(() -> CourseScopeService.resolveStudentsByIdentity(studentRepository, emailOrUsername).stream().findFirst())
                .orElseThrow(() -> new RuntimeException("Student not found: " + emailOrUsername));
    }

    @PostMapping("/switch-course")
    public String switchCourse(
            @RequestParam(value = "courseId", required = false) Long courseId,
            Principal principal,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        if (courseId == null) {
            redirectAttributes.addFlashAttribute("error", "Please select a valid course.");
            return resolvePostSwitchRedirect(request, "/student/home");
        }
        Student currentStudent = getCurrentStudent(principal);

        if (!isStudentEnrolledInCourse(currentStudent, courseId)) {
            redirectAttributes.addFlashAttribute("error", "You are not enrolled in that course.");
            return "redirect:/student/home";
        }

        if (courseScopeService != null) {
            courseScopeService.setActiveCourseIdForCurrentUser(courseId);
        }
        HttpSession session = request.getSession(true);
        session.setAttribute(CourseScopeService.ACTIVE_COURSE_SESSION_KEY, courseId);
        redirectAttributes.addFlashAttribute("success", "Active course switched successfully.");
        return resolvePostSwitchRedirect(request, "/student/home");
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
            if (path == null || !path.startsWith("/") || path.startsWith("//") || path.contains("/student/switch-course")) {
                return "redirect:" + fallbackPath;
            }
            String query = uri.getRawQuery();
            return "redirect:" + path + (query != null && !query.isBlank() ? "?" + query : "");
        } catch (Exception e) {
            return "redirect:" + fallbackPath;
        }
    }
    
    private boolean isAssessmentOpen(Assessment assessment) {
        if (assessment == null) return false;
        List<Deadline> deadlines = deadlineService.getDeadlinesByAssessmentId(assessment.getId());
        if (deadlines.isEmpty()) {
            return true;
        }

        long nowMillis = System.currentTimeMillis();
        for (Deadline deadline : deadlines) {
            long openMillis = deadline.getOpenDate() != null ? deadline.getOpenDate().getTime() : 0L;
            long closeMillis = deadline.getDate() != null ? (deadline.getDate().getTime() + 86399999L) : Long.MAX_VALUE;

            if (nowMillis >= openMillis && nowMillis <= closeMillis) {
                return true;
            }
        }
        return false;
    }
    
    private Deadline getAssessmentDeadline(Assessment assessment) {
        List<Deadline> deadlines = deadlineService.getDeadlinesByAssessmentId(assessment.getId());
        return deadlines.isEmpty() ? null : deadlines.get(0);
    }

    private boolean isSubmissionNotYetOpen(Assessment assessment) {
        if (assessment == null) return false;
        java.time.LocalDateTime openAt = assessment.getEffectiveSubmissionOpenAt();
        return openAt != null && java.time.LocalDateTime.now().isBefore(openAt);
    }

    private boolean isSubmissionOpen(Assessment assessment) {
        if (assessment == null) return false;
        java.time.LocalDateTime openAt = assessment.getEffectiveSubmissionOpenAt();
        java.time.LocalDateTime deadlineAt = assessment.getEffectiveSubmissionDeadline();
        if (openAt != null || deadlineAt != null) {
            java.time.LocalDateTime now = java.time.LocalDateTime.now();
            if (openAt != null && now.isBefore(openAt)) {
                return false;
            }
            if (deadlineAt != null && now.isAfter(deadlineAt)) {
                return false;
            }
            return true;
        }
        return isAssessmentOpen(assessment);
    }

    private boolean isStudentAssignedToAssessment(Student student, Assessment assessment) {
        if (student == null || assessment == null) return false;
        if (studentAssessmentAssignmentRepository.existsByAssessmentAndStudent(assessment, student)) {
            return true;
        }
        if (student.getEmail() != null) {
            try {
                List<Student> candidates = studentRepository.findAllByEmailIgnoreCase(student.getEmail());
                if (candidates != null) {
                    for (Student s : candidates) {
                        if (studentAssessmentAssignmentRepository.existsByAssessmentAndStudent(assessment, s)) {
                            return true;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        return false;
    }

    private boolean isStudentEligibleForSubmission(Student student, Assessment assessment) {
        if (student == null || assessment == null) return false;
        if (!Boolean.TRUE.equals(assessment.getRequiresSubmission())) return false;

        return assessment.getCourse() != null && isStudentEnrolledInCourse(student, assessment.getCourse().getId());
    }

    private StudentAssessmentAssignment getAssignmentForStudent(Student student, Assessment assessment) {
        if (assessment == null || student == null) return null;
        List<StudentAssessmentAssignment> assignments = studentAssessmentAssignmentRepository.findByAssessment(assessment);
        if (assignments == null) return null;
        for (StudentAssessmentAssignment a : assignments) {
            if (a.getStudent() != null) {
                if (student.getId() != null && student.getId().equals(a.getStudent().getId())) {
                    return a;
                }
                if (student.getEmail() != null && a.getStudent().getEmail() != null
                        && student.getEmail().equalsIgnoreCase(a.getStudent().getEmail())) {
                    return a;
                }
            }
        }
        return null;
    }

    private List<Student> getGroupmates(Student student, Long courseId) {
        if (student == null || student.getId() == null) {
            return List.of();
        }

        List<Student> teamMembers = getTeamMembersForCourse(student, courseId);
        List<Student> groupmates = teamMembers.stream()
            .filter(member -> member != null && member.getId() != null && !student.getId().equals(member.getId()))
            .collect(Collectors.toList());
        return sortStudentsAlphabetically(groupmates);
    }

    private Map<Long, Map<Integer, String>> extractRubricComments(Map<String, String> formData, String prefix) {
    Map<Long, Map<Integer, String>> rubricComments = new HashMap<>();
    
    for (Map.Entry<String, String> entry : formData.entrySet()) {
        String key = entry.getKey();
        if (key.startsWith(prefix + "rubric_") && key.contains("_comment_")) {
            try {
                String suffix = key.substring((prefix + "rubric_").length());
                String[] parts = suffix.split("_comment_");
                if (parts.length == 2) {
                    Long rubricId = Long.parseLong(parts[0]);
                    Integer commentIndex = Integer.parseInt(parts[1]);
                    
                    rubricComments.computeIfAbsent(rubricId, k -> new HashMap<>())
                        .put(commentIndex, entry.getValue());
                }
            } catch (NumberFormatException e) {
            }
        }
    }
    
    return rubricComments;
}
    
    private List<Student> sortStudentsAlphabetically(List<Student> students) {
        if (students == null) return new java.util.ArrayList<>();
        return students.stream()
                .sorted((s1, s2) -> {
                    String name1 = (s1.getUsername() != null && !s1.getUsername().trim().isEmpty()) ? s1.getUsername() : (s1.getEmail() != null ? s1.getEmail() : "");
                    String name2 = (s2.getUsername() != null && !s2.getUsername().trim().isEmpty()) ? s2.getUsername() : (s2.getEmail() != null ? s2.getEmail() : "");
                    return name1.compareToIgnoreCase(name2);
                })
                .collect(Collectors.toList());
    }

    @GetMapping("/home")
    public String studentHome(Model model, Principal principal) {
        
        Function<Object, Boolean> isRubricType = component -> component instanceof Rubric;

        Function<Assessment, Map<String, Map<String, List<Object>>>> groupAssessmentComponents = assessment -> {
            
            Map<String, Map<String, List<Object>>> finalGroup = new LinkedHashMap<>();
            final String DUMMY_KEY = "ASSESSMENT_GROUPING"; 
            
            Stream<Object> combinedComponents = Stream.empty();
            if (assessment.getRubrics() != null) {
                combinedComponents = assessment.getRubrics().stream().map(r -> (Object)r);
            }
            
            List<Object> components = combinedComponents.collect(Collectors.toList());

            Map<String, List<Object>> byAssessType = components.stream()
                .collect(Collectors.groupingBy(c -> {
                    if (c instanceof Rubric) {
                        return ((Rubric) c).getAssessmentTypes(); 
                    }
                    return "Unknown";
                }, LinkedHashMap::new, Collectors.toList()));

            finalGroup.put(DUMMY_KEY, byAssessType);

            return finalGroup;
        };
        
        Student currentStudent = getCurrentStudent(principal);
        Long currentCourseId = resolveCurrentCourseId(currentStudent);
        
        List<Assessment> allAssignedAssessments = assessmentService.findAllAssessmentsWithRubrics().stream()
            .filter(a -> isStudentAssignedToAssessment(currentStudent, a))
            .collect(Collectors.toList());
        List<Assessment> allAssessments = allAssignedAssessments.stream()
            .filter(a -> currentCourseId == null || (a.getCourse() != null && currentCourseId.equals(a.getCourse().getId())))
            .collect(Collectors.toList());
        List<Deadline> allDeadlines = currentCourseId == null
            ? List.of()
            : deadlineService.getDeadlinesByCourseId(currentCourseId);
        long nowMillis = System.currentTimeMillis();
        List<Long> assignedAssessmentIds = allAssessments.stream().map(Assessment::getId).collect(Collectors.toList());
        List<Deadline> studentDeadlines = allDeadlines.stream()
            .filter(d -> d.getAssessmentId() != null && assignedAssessmentIds.contains(d.getAssessmentId()))
            .filter(d -> d.getDate() != null && (d.getDate().getTime() + 86399999L) >= nowMillis)
            .collect(Collectors.toList());
        
        Group currentCourseGroup = resolveStudentGroupForCourse(currentStudent, currentCourseId);
        boolean hasGroup = currentCourseGroup != null;
        
        if (hasGroup) {
            Map<Long, Map<String, Object>> assessmentProgress = new HashMap<>();
            List<Student> teamMembers = getTeamMembersForCourse(currentStudent, currentCourseId);
            for (Assessment assessment : allAssessments) { 
                Map<String, Object> progress = markService.getAssessmentProgress(currentStudent, assessment, teamMembers);
                assessmentProgress.put(assessment.getId(), progress);
            }
            model.addAttribute("assessmentProgress", assessmentProgress);
        }
        
        Map<Long, Boolean> assessmentAccessMap = new HashMap<>();
        Map<Long, Deadline> assessmentDeadlineMap = new HashMap<>();
        Map<Long, Boolean> selfAssessmentMap = new HashMap<>();
        Map<Long, Boolean> peerAssessmentMap = new HashMap<>();
        Map<Long, Boolean> groupAssessmentMap = new HashMap<>();
        for (Assessment assessment : allAssessments) {
            boolean isOpen = isAssessmentOpen(assessment);
            assessmentAccessMap.put(assessment.getId(), isOpen);
            
            Deadline deadline = getAssessmentDeadline(assessment);
            if (deadline != null) {
                assessmentDeadlineMap.put(assessment.getId(), deadline);
            }
            
            StudentAssessmentAssignment assignment = getAssignmentForStudent(currentStudent, assessment);
            if (assignment != null) {
                selfAssessmentMap.put(assessment.getId(), Boolean.TRUE.equals(assignment.getSelfAssessment()));
                peerAssessmentMap.put(assessment.getId(), Boolean.TRUE.equals(assignment.getPeerAssessment()));
                groupAssessmentMap.put(assessment.getId(), Boolean.TRUE.equals(assignment.getGroupAssessment()));
            }
        }
        
        model.addAttribute("allAssessments", allAssessments); 
        model.addAttribute("currentStudent", currentStudent);
        model.addAttribute("allDeadlines", allDeadlines); 
        model.addAttribute("deadlines", studentDeadlines); 
        model.addAttribute("hasGroup", hasGroup);
        model.addAttribute("assessmentAccessMap", assessmentAccessMap);
        model.addAttribute("assessmentDeadlineMap", assessmentDeadlineMap);
        model.addAttribute("selfAssessmentMap", selfAssessmentMap);
        model.addAttribute("peerAssessmentMap", peerAssessmentMap);
        model.addAttribute("groupAssessmentMap", groupAssessmentMap);
        model.addAttribute("groupAssessmentComponents", groupAssessmentComponents);
        model.addAttribute("isRubricType", isRubricType);

        List<Assessment> submissionAssessments = assessmentRepository.findAll().stream()
                .filter(a -> currentCourseId != null
                        && a.getCourse() != null
                        && currentCourseId.equals(a.getCourse().getId()))
                .filter(a -> Boolean.TRUE.equals(a.getRequiresSubmission()))
                .filter(a -> isStudentEligibleForSubmission(currentStudent, a))
                .collect(Collectors.toList());

        long pendingSubmissionsCount = submissionAssessments.stream()
                .filter(a -> assessmentSubmissionService.getSubmissionForStudent(a, currentStudent).isEmpty())
                .count();

        model.addAttribute("submissionAssessmentsCount", submissionAssessments.size());
        model.addAttribute("pendingSubmissionsCount", pendingSubmissionsCount);
        
        return "student_home";
    }
    
    @GetMapping("/assessments")
    public String listAssessments(Model model, Principal principal) {
        
        Student currentStudent = getCurrentStudent(principal);
        Long currentCourseId = resolveCurrentCourseId(currentStudent);
        
        List<Assessment> allAssigned = assessmentRepository.findAll().stream()
            .filter(a -> isStudentAssignedToAssessment(currentStudent, a))
            .collect(Collectors.toList());
        List<Assessment> assessments = allAssigned.stream()
            .filter(a -> currentCourseId == null || (a.getCourse() != null && currentCourseId.equals(a.getCourse().getId())))
            .collect(Collectors.toList());
        List<Assessment> peerSelfAssessments = new ArrayList<>();
        
        for (Assessment assessment : assessments) {
            List<Rubric> rubrics = assessment.getRubrics();
            
            boolean hasComponents = (rubrics != null && !rubrics.isEmpty()) || 
                                    (assessment.getIndividualCommentLabels() != null && !assessment.getIndividualCommentLabels().isEmpty()) ||
                                    (assessment.getGroupCommentLabels() != null && !assessment.getGroupCommentLabels().isEmpty());
            
            if (hasComponents && isAssessmentOpen(assessment)) {
                peerSelfAssessments.add(assessment);
            }
        }
        
        Group currentGroup = resolveStudentGroupForCourse(currentStudent, currentCourseId);
        model.addAttribute("assessments", peerSelfAssessments);
        model.addAttribute("currentStudent", currentStudent);
        model.addAttribute("group", currentGroup);

        List<Student> teamMembers = getTeamMembersForCourse(currentStudent, currentCourseId);
        model.addAttribute("teamMembers", teamMembers);
        
        Map<Long, Deadline> assessmentDeadlineMap = new HashMap<>();
        Map<Long, Boolean> selfAssessmentMap = new HashMap<>();
        Map<Long, Boolean> peerAssessmentMap = new HashMap<>();
        Map<Long, Boolean> groupAssessmentMap = new HashMap<>();
        Map<Long, AssessmentSubmission> submissionMap = new HashMap<>();
        Map<Long, Integer> doodleCountMap = new HashMap<>();

        for (Assessment assessment : peerSelfAssessments) {
            Deadline deadline = getAssessmentDeadline(assessment);
            if (deadline != null) {
                assessmentDeadlineMap.put(assessment.getId(), deadline);
            }
            
            StudentAssessmentAssignment assignment = getAssignmentForStudent(currentStudent, assessment);
            if (assignment != null) {
                selfAssessmentMap.put(assessment.getId(), Boolean.TRUE.equals(assignment.getSelfAssessment()));
                peerAssessmentMap.put(assessment.getId(), Boolean.TRUE.equals(assignment.getPeerAssessment()));
                groupAssessmentMap.put(assessment.getId(), Boolean.TRUE.equals(assignment.getGroupAssessment()));
            }

            if (Boolean.TRUE.equals(assessment.getRequiresSubmission())) {
                var subOpt = assessmentSubmissionService.getSubmissionForStudent(assessment, currentStudent);
                if (subOpt.isPresent()) {
                    submissionMap.put(assessment.getId(), subOpt.get());
                    int count = assessmentSubmissionService.getAnnotationsForSubmission(subOpt.get()).size();
                    doodleCountMap.put(assessment.getId(), count);
                } else {
                    doodleCountMap.put(assessment.getId(), 0);
                }
            }
        }
        model.addAttribute("assessmentDeadlineMap", assessmentDeadlineMap);
        model.addAttribute("selfAssessmentMap", selfAssessmentMap);
        model.addAttribute("peerAssessmentMap", peerAssessmentMap);
        model.addAttribute("groupAssessmentMap", groupAssessmentMap);
        model.addAttribute("submissionMap", submissionMap);
        model.addAttribute("doodleCountMap", doodleCountMap);
        
        return "student_assessments";
    }

    @GetMapping("/submissions")
    public String listStudentSubmissions(Model model, Principal principal) {
        Student currentStudent = getCurrentStudent(principal);
        Long currentCourseId = resolveCurrentCourseId(currentStudent);

        List<Assessment> allEligible = assessmentRepository.findAll().stream()
                .filter(a -> Boolean.TRUE.equals(a.getRequiresSubmission()))
                .filter(a -> isStudentEligibleForSubmission(currentStudent, a))
                .sorted(Comparator.comparing(Assessment::getId))
                .collect(Collectors.toList());
        List<Assessment> submissionAssessments = allEligible.stream()
                .filter(a -> currentCourseId == null || (a.getCourse() != null && currentCourseId.equals(a.getCourse().getId())))
                .collect(Collectors.toList());

        Map<Long, Deadline> assessmentDeadlineMap = new HashMap<>();
        Map<Long, Boolean> assessmentOpenMap = new HashMap<>();
        Map<Long, Boolean> submissionNotYetOpenMap = new HashMap<>();
        Map<Long, java.time.LocalDateTime> submissionOpenAtMap = new HashMap<>();
        Map<Long, java.time.LocalDateTime> submissionDeadlineMap = new HashMap<>();
        Map<Long, AssessmentSubmission> submissionMap = new HashMap<>();
        Map<Long, Integer> doodleCountMap = new HashMap<>();

        int totalRequired = submissionAssessments.size();
        int totalSubmitted = 0;
        int totalPending = 0;
        int totalWithDoodles = 0;

        for (Assessment assessment : submissionAssessments) {
            doodleCountMap.put(assessment.getId(), 0);
            boolean isOpen = isSubmissionOpen(assessment);
            assessmentOpenMap.put(assessment.getId(), isOpen);
            submissionNotYetOpenMap.put(assessment.getId(), isSubmissionNotYetOpen(assessment));

            java.time.LocalDateTime subOpenAt = assessment.getEffectiveSubmissionOpenAt();
            if (subOpenAt != null) {
                submissionOpenAtMap.put(assessment.getId(), subOpenAt);
            }
            java.time.LocalDateTime subDeadlineAt = assessment.getEffectiveSubmissionDeadline();
            if (subDeadlineAt != null) {
                submissionDeadlineMap.put(assessment.getId(), subDeadlineAt);
            }

            Deadline deadline = getAssessmentDeadline(assessment);
            if (deadline != null) {
                assessmentDeadlineMap.put(assessment.getId(), deadline);
            }

            var subOpt = assessmentSubmissionService.getSubmissionForStudent(assessment, currentStudent);
            if (subOpt.isPresent()) {
                var sub = subOpt.get();
                submissionMap.put(assessment.getId(), sub);
                totalSubmitted++;

                int count = assessmentSubmissionService.getAnnotationsForSubmission(sub).size();
                doodleCountMap.put(assessment.getId(), count);
                if (count > 0) {
                    totalWithDoodles++;
                }
            } else {
                totalPending++;
            }
        }

        Course currentCourse = currentCourseId != null 
                ? courseRepository.findById(currentCourseId).orElse(currentStudent.getCourse())
                : currentStudent.getCourse();

        model.addAttribute("assessments", submissionAssessments);
        model.addAttribute("currentStudent", currentStudent);
        model.addAttribute("group", currentStudent.getGroup());
        model.addAttribute("course", currentCourse);
        model.addAttribute("assessmentDeadlineMap", assessmentDeadlineMap);
        model.addAttribute("assessmentOpenMap", assessmentOpenMap);
        model.addAttribute("submissionNotYetOpenMap", submissionNotYetOpenMap);
        model.addAttribute("submissionOpenAtMap", submissionOpenAtMap);
        model.addAttribute("submissionDeadlineMap", submissionDeadlineMap);
        model.addAttribute("submissionMap", submissionMap);
        model.addAttribute("doodleCountMap", doodleCountMap);

        model.addAttribute("totalRequired", totalRequired);
        model.addAttribute("totalSubmitted", totalSubmitted);
        model.addAttribute("totalPending", totalPending);
        model.addAttribute("totalWithDoodles", totalWithDoodles);

        return "student_submissions";
    }

    @GetMapping("/assessment/{assessmentId}/submit")
    public String showAssessmentSubmitPage(
            @PathVariable("assessmentId") Long assessmentId,
            Model model,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        Student currentStudent = getCurrentStudent(principal);

        Assessment assessment = assessmentRepository.findById(assessmentId).orElse(null);
        if (assessment == null || !Boolean.TRUE.equals(assessment.getRequiresSubmission())) {
            redirectAttributes.addFlashAttribute("error", "Assessment not found or does not require a report submission.");
            return "redirect:/student/submissions";
        }

        if (!isStudentEligibleForSubmission(currentStudent, assessment)) {
            redirectAttributes.addFlashAttribute("error", "You are not eligible to submit for this assessment.");
            return "redirect:/student/submissions";
        }

        boolean isOpen = isSubmissionOpen(assessment);
        boolean isNotYetOpen = isSubmissionNotYetOpen(assessment);
        Deadline deadline = getAssessmentDeadline(assessment);
        var subOpt = assessmentSubmissionService.getSubmissionForStudent(assessment, currentStudent);
        int doodleCount = subOpt.map(s -> assessmentSubmissionService.getAnnotationsForSubmission(s).size()).orElse(0);

        Group currentGroup = resolveStudentGroupForCourse(currentStudent, assessment.getCourse().getId());
        model.addAttribute("assessment", assessment);
        model.addAttribute("currentStudent", currentStudent);
        model.addAttribute("group", currentGroup);
        model.addAttribute("course", assessment.getCourse());
        model.addAttribute("isOpen", isOpen);
        model.addAttribute("isNotYetOpen", isNotYetOpen);
        model.addAttribute("submissionOpenAt", assessment.getEffectiveSubmissionOpenAt());
        model.addAttribute("submissionDeadline", assessment.getEffectiveSubmissionDeadline());
        model.addAttribute("deadline", deadline);
        model.addAttribute("submission", subOpt.orElse(null));
        model.addAttribute("doodleCount", doodleCount);

        return "student_submit_single";
    }

    @PostMapping("/assessment/{assessmentId}/upload")
    public String uploadAssessmentSubmission(
            @PathVariable("assessmentId") Long assessmentId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "redirectSource", required = false) String redirectSource,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        String redirectTarget = "assessments".equalsIgnoreCase(redirectSource)
                ? "redirect:/student/assessments"
                : ("single".equalsIgnoreCase(redirectSource)
                        ? "redirect:/student/assessment/" + assessmentId + "/submit"
                        : "redirect:/student/submissions");

        Student currentStudent = getCurrentStudent(principal);

        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElse(null);

        if (assessment == null || !Boolean.TRUE.equals(assessment.getRequiresSubmission())) {
            redirectAttributes.addFlashAttribute("error", "This assessment does not accept submissions.");
            return redirectTarget;
        }

        if (!isStudentEligibleForSubmission(currentStudent, assessment)) {
            redirectAttributes.addFlashAttribute("error", "You are not eligible to submit for this assessment.");
            return redirectTarget;
        }

        Group submissionGroup = resolveStudentGroupForCourse(currentStudent, assessment.getCourse().getId());
        if ("GROUP".equalsIgnoreCase(assessment.getSubmissionScope()) && submissionGroup == null) {
            redirectAttributes.addFlashAttribute("error", "This assessment requires a group submission, but you are not assigned to any group.");
            return redirectTarget;
        }

        if (!isSubmissionOpen(assessment)) {
            if (isSubmissionNotYetOpen(assessment)) {
                redirectAttributes.addFlashAttribute("error", "Submissions for this assessment have not opened yet.");
            } else {
                redirectAttributes.addFlashAttribute("error", "The submission deadline for this assessment has passed.");
            }
            return redirectTarget;
        }

        if (file == null || file.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Please select a valid PDF file to upload.");
            return redirectTarget;
        }

        try {
            assessmentSubmissionService.saveSubmission(
                    assessment,
                    assessment.getCourse(),
                    submissionGroup,
                    currentStudent,
                    file
            );
            redirectAttributes.addFlashAttribute("success", "Your report '" + file.getOriginalFilename() + "' was uploaded successfully.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Failed to upload report: " + e.getMessage());
        }

        return redirectTarget;
    }

    @GetMapping("/assessment/{assessmentId}/submission/file")
    public ResponseEntity<Resource> downloadSubmissionFile(
            @PathVariable("assessmentId") Long assessmentId,
            Principal principal) {

        Student currentStudent = getCurrentStudent(principal);

        Assessment assessment = assessmentRepository.findById(assessmentId).orElse(null);
        if (assessment == null) {
            return ResponseEntity.notFound().build();
        }

        var submissionOpt = assessmentSubmissionService.getSubmissionForStudent(assessment, currentStudent);
        if (submissionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var submission = submissionOpt.get();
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

    @GetMapping("/assessment/{assessmentId}/submission/annotations")
    @ResponseBody
    @Transactional(readOnly = true)
    public ResponseEntity<List<SubmissionAnnotation>> getSubmissionAnnotations(
            @PathVariable("assessmentId") Long assessmentId,
            Principal principal) {

        Student currentStudent = getCurrentStudent(principal);

        Assessment assessment = assessmentRepository.findById(assessmentId).orElse(null);
        if (assessment == null) {
            return ResponseEntity.notFound().build();
        }

        var submissionOpt = assessmentSubmissionService.getSubmissionForStudent(assessment, currentStudent);
        if (submissionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        List<SubmissionAnnotation> annotations =
                assessmentSubmissionService.getAnnotationsForSubmission(submissionOpt.get());

        return ResponseEntity.ok(annotations);
    }

    @GetMapping("/assessment/{assessmentId}/submission/view")
    public String viewSubmissionWithDoodles(
            @PathVariable("assessmentId") Long assessmentId,
            Model model,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        Student currentStudent = getCurrentStudent(principal);

        Assessment assessment = assessmentRepository.findById(assessmentId).orElse(null);
        if (assessment == null) {
            redirectAttributes.addFlashAttribute("error", "Assessment not found.");
            return "redirect:/student/submissions";
        }

        var submissionOpt = assessmentSubmissionService.getSubmissionForStudent(assessment, currentStudent);
        if (submissionOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "No report submission found for this assessment.");
            return "redirect:/student/submissions";
        }

        var submission = submissionOpt.get();
        model.addAttribute("assessment", assessment);
        model.addAttribute("submission", submission);
        model.addAttribute("pdfUrl", "/student/assessment/" + assessmentId + "/submission/file");
        model.addAttribute("annotationsUrl", "/student/assessment/" + assessmentId + "/submission/annotations");
        model.addAttribute("readOnly", true);

        return "student_submission_view";
    }
    
    @GetMapping("/assessment/{assessmentId}/evaluate/{studentId}")
public String showPeerAssessmentForm(@PathVariable Long assessmentId, 
                                     @PathVariable Long studentId,
                                     Model model, 
                                     Principal principal,
                                     RedirectAttributes redirectAttributes) {
    
    Student evaluator = getCurrentStudent(principal);
    
    Assessment assessment = assessmentRepository.findById(assessmentId)
            .orElseThrow(() -> new RuntimeException("Assessment not found"));
    
    if (assessment.getCourse() == null || !isStudentEnrolledInCourse(evaluator, assessment.getCourse().getId())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to access this assessment.");
        return "redirect:/student/assessments";
    }

    if (!isAssessmentOpen(assessment)) {
        redirectAttributes.addFlashAttribute("error", 
            "This assessment is not currently open for evaluation.");
        return "redirect:/student/assessments";
    }

    StudentAssessmentAssignment assignment = getAssignmentForStudent(evaluator, assessment);
    if (assignment == null) {
        redirectAttributes.addFlashAttribute("error", "You are not assigned to this assessment.");
        return "redirect:/student/assessments";
    }
    
    Student evaluatedStudent = studentRepository.findById(studentId)
            .orElseThrow(() -> new RuntimeException("Evaluated student not found"));
            
    boolean isSelfAssessmentCheck = evaluator.getId().equals(evaluatedStudent.getId());
    if (isSelfAssessmentCheck && !Boolean.TRUE.equals(assignment.getSelfAssessment())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to perform self-assessment for this assessment.");
        return "redirect:/student/assessments";
    }
    if (!isSelfAssessmentCheck && !Boolean.TRUE.equals(assignment.getPeerAssessment())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to perform peer assessment for this assessment.");
        return "redirect:/student/assessments";
    }
    
    if (!evaluator.getId().equals(evaluatedStudent.getId())) {
        Group evaluatorGroup = resolveStudentGroupForCourse(evaluator, assessment.getCourse().getId());
        Group evaluatedGroup = resolveStudentGroupForCourse(evaluatedStudent, assessment.getCourse().getId());
        if (evaluatorGroup == null || evaluatedGroup == null ||
            !evaluatorGroup.getId().equals(evaluatedGroup.getId())) {
            redirectAttributes.addFlashAttribute("error", "You can only evaluate members of your own group.");
            return "redirect:/student/assessments";
        }
    }
    
    List<Rubric> assessmentRubrics = assessment.getRubrics().stream()
        .filter(r -> r.getAssessmentTypes() != null && 
                     !r.getAssessmentTypes().equalsIgnoreCase("Group Assessment"))
        .collect(Collectors.toList());
    
    List<Mark> existingMarks = markService.getMarksForStudentEvaluation(evaluator, evaluatedStudent, assessment).stream()
        .filter(m -> !"Group Assessment".equalsIgnoreCase(m.getAssessmentType()))
        .collect(Collectors.toList());
    boolean hasExistingEvaluation = !existingMarks.isEmpty();
    
    List<AssessmentComment> existingComments = commentService.getExistingComments(
        evaluator.getId(),
        AssessmentComment.EvaluatorType.STUDENT,
        evaluatedStudent,
        assessment
    ).stream()
    .filter(c -> c.getRubricAssessmentType() == null || 
                 !c.getRubricAssessmentType().equalsIgnoreCase("Group Assessment"))
    .filter(c -> c.getRubricId() == null) 
    .sorted((c1, c2) -> Integer.compare(c1.getCommentIndex(), c2.getCommentIndex()))
    .collect(Collectors.toList());
    

    Map<Long, List<AssessmentComment>> existingRubricComments = new HashMap<>();
    for (Rubric rubric : assessmentRubrics) {
        if (rubric.getRubricCommentCount() != null && rubric.getRubricCommentCount() > 0) {
            List<AssessmentComment> rubricCommentsList = commentService.getExistingComments(
                evaluator.getId(),
                AssessmentComment.EvaluatorType.STUDENT,
                evaluatedStudent,
                assessment
            ).stream()
            .filter(c -> c.getRubricId() != null && c.getRubricId().equals(rubric.getId()))
            .sorted((c1, c2) -> Integer.compare(c1.getCommentIndex(), c2.getCommentIndex()))
            .collect(Collectors.toList());
            
            existingRubricComments.put(rubric.getId(), rubricCommentsList);
        }
    }
    
    Map<Long, Mark> existingRubricMarksMap = existingMarks.stream()
            .filter(m -> m.getRubric() != null && m.getSubRubric() == null)
            .collect(Collectors.toMap(m -> m.getRubric().getId(), m -> m, (m1, m2) -> m1));
    
    Map<Long, Mark> existingSubRubricMarksMap = existingMarks.stream()
            .filter(m -> m.getSubRubric() != null)
            .collect(Collectors.toMap(m -> m.getSubRubric().getId(), m -> m, (m1, m2) -> m1));
    
    Deadline deadline = getAssessmentDeadline(assessment);
    
    model.addAttribute("assessment", assessment);
    model.addAttribute("rubrics", assessmentRubrics);
    model.addAttribute("evaluator", evaluator);
    model.addAttribute("evaluatedStudent", evaluatedStudent);
    model.addAttribute("existingRubricMarks", existingRubricMarksMap);
    model.addAttribute("existingSubRubricMarks", existingSubRubricMarksMap);
    model.addAttribute("existingComments", existingComments);
    model.addAttribute("existingRubricComments", existingRubricComments); 
    model.addAttribute("hasExistingEvaluation", hasExistingEvaluation);
    model.addAttribute("isSelfAssessment", evaluator.getId().equals(evaluatedStudent.getId()));
    model.addAttribute("isTeamEvaluation", false);
    model.addAttribute("deadline", deadline);
    
    return "peer_assessment_form";
}

    
   @PostMapping("/assessment/{assessmentId}/evaluate/{studentId}/submit")
   @Transactional
public String submitPeerAssessment(@PathVariable Long assessmentId,
                                   @PathVariable Long studentId,
                                   @RequestParam Map<String, String> formData,
                                   Principal principal,
                                   RedirectAttributes redirectAttributes) {
    
    Student evaluator = getCurrentStudent(principal);
    
    Assessment assessment = assessmentRepository.findById(assessmentId)
            .orElseThrow(() -> new RuntimeException("Assessment not found"));
    
    if (assessment.getCourse() == null || !isStudentEnrolledInCourse(evaluator, assessment.getCourse().getId())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to access this assessment.");
        return "redirect:/student/assessments";
    }

    if (!isAssessmentOpen(assessment)) {
        redirectAttributes.addFlashAttribute("error", 
            "This assessment has been closed. Submissions are no longer accepted.");
        return "redirect:/student/assessments";
    }

    StudentAssessmentAssignment assignment = getAssignmentForStudent(evaluator, assessment);
    if (assignment == null) {
        redirectAttributes.addFlashAttribute("error", "You are not assigned to this assessment.");
        return "redirect:/student/assessments";
    }
    
    Student evaluatedStudent = studentRepository.findById(studentId)
            .orElseThrow(() -> new RuntimeException("Evaluated student not found"));
            
    boolean isSelfAssessmentCheck = evaluator.getId().equals(evaluatedStudent.getId());
    if (isSelfAssessmentCheck && !Boolean.TRUE.equals(assignment.getSelfAssessment())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to perform self-assessment for this assessment.");
        return "redirect:/student/assessments";
    }
    if (!isSelfAssessmentCheck && !Boolean.TRUE.equals(assignment.getPeerAssessment())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to perform peer assessment for this assessment.");
        return "redirect:/student/assessments";
    }
    
    if (!evaluator.getId().equals(evaluatedStudent.getId())) {
        Group evaluatorGroup = resolveStudentGroupForCourse(evaluator, assessment.getCourse().getId());
        Group evaluatedGroup = resolveStudentGroupForCourse(evaluatedStudent, assessment.getCourse().getId());
        if (evaluatorGroup == null || evaluatedGroup == null ||
            !evaluatorGroup.getId().equals(evaluatedGroup.getId())) {
            redirectAttributes.addFlashAttribute("error", "You can only evaluate members of your own group.");
            return "redirect:/student/assessments";
        }
    }
    
    List<String> commentTexts = new ArrayList<>();
    List<String> commentLabels = assessment.getIndividualCommentLabels();
    
    if (commentLabels != null && !commentLabels.isEmpty()) {
        for (int i = 0; i < commentLabels.size(); i++) {
            int minLength = assessment.getIndividualCommentMinLength(i);
            String commentKey = "comment_" + i;
            String commentText = formData.get(commentKey);
            
            if (commentText == null || commentText.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", 
                    "Comment " + (i + 1) + " is required!");
                return "redirect:/student/assessment/" + assessmentId + "/evaluate/" + studentId;
            }
            
            if (commentText.trim().length() < minLength) {
                redirectAttributes.addFlashAttribute("error", 
                    "Comment " + (i + 1) + " must be at least " + minLength + " characters!");
                return "redirect:/student/assessment/" + assessmentId + "/evaluate/" + studentId;
            }
            
            commentTexts.add(commentText.trim());
        }
    }
    
    Map<Long, Map<Integer, String>> rubricComments = extractRubricComments(formData, "");
    
    // Delete existing marks
    List<Mark> existingMarks = markService.getMarksForStudentEvaluation(evaluator, evaluatedStudent, assessment).stream()
        .filter(m -> !"Group Assessment".equalsIgnoreCase(m.getAssessmentType()))
        .collect(Collectors.toList());
    if (!existingMarks.isEmpty()) {
        markRepository.deleteAll(existingMarks);
    }
    
    List<AssessmentComment> existingRubricComments = commentService.getExistingComments(
        evaluator.getId(),
        AssessmentComment.EvaluatorType.STUDENT,
        evaluatedStudent,
        assessment
    ).stream()
    .filter(c -> c.getRubricId() != null)
    .collect(Collectors.toList());
    
    if (!existingRubricComments.isEmpty()) {
        commentService.deleteComments(existingRubricComments);
    }
    
    List<Mark> marks = new ArrayList<>();
    boolean isSelfAssessment = evaluator.getId().equals(evaluatedStudent.getId());
    String assessmentType = isSelfAssessment ? "Self Assessment" : "Peer Assessment";
    
    for (Map.Entry<String, String> entry : formData.entrySet()) {
        String paramName = entry.getKey();
        String paramValue = entry.getValue();
        
        if (paramName.startsWith("comment_") || 
            (paramName.startsWith("rubric_") && paramName.contains("_comment_"))) {
            continue;
        }
        
        try {
            if (paramName.startsWith("rubric_")) {
                Long rubricId = Long.parseLong(paramName.substring("rubric_".length()));
                Long ratingId = Long.parseLong(paramValue);
                
                Rubric rubric = rubricRepository.findById(rubricId)
                        .orElseThrow(() -> new RuntimeException("Rubric not found: " + rubricId));
                
                AssessmentOwnership.requireRubric(assessment, rubric);
                Rating rating = ratingRepository.findById(ratingId)
                        .orElseThrow(() -> new RuntimeException("Rating not found: " + ratingId));
                AssessmentOwnership.requireRating(assessment, rating);
                
                Mark mark = new Mark();
                mark.setEvaluatorStudent(evaluator);
                mark.setEvaluatedStudent(evaluatedStudent);
                mark.setAssessment(assessment);
                mark.setRubric(rubric);
                mark.setSubRubric(null);
                mark.setRating(rating);
                mark.setMarkValue(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                mark.setClo(rubric.getClo());
                mark.setCloMarks(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                mark.setAssessmentType(assessmentType);
                mark.setStatus(Mark.SubmissionStatus.FINAL);
                
                marks.add(mark);
            }
            else if (paramName.startsWith("subRubric_")) {
                Long subRubricId = Long.parseLong(paramName.substring("subRubric_".length()));
                Long ratingId = Long.parseLong(paramValue);
                
                com.capstone.adproject.model.SubRubric subRubric = null;
                Rubric parentRubric = null;
                
                for (Rubric r : assessment.getRubrics()) {
                    if (r.getSubRubrics() != null) {
                        for (com.capstone.adproject.model.SubRubric sr : r.getSubRubrics()) {
                            if (sr.getId().equals(subRubricId)) {
                                subRubric = sr;
                                parentRubric = r;
                                break;
                            }
                        }
                    }
                    if (subRubric != null) break;
                }
                
                if (subRubric == null) {
                    throw new RuntimeException("SubRubric not found: " + subRubricId);
                }
                
                Rating rating = ratingRepository.findById(ratingId)
                        .orElseThrow(() -> new RuntimeException("Rating not found: " + ratingId));
                
                AssessmentOwnership.requireRating(assessment, rating);
                
                Rubric resolvedParentRubric = parentRubric;
                if (resolvedParentRubric == null) {
                    throw new RuntimeException("Parent rubric not found for subRubric: " + subRubricId);
                }

                Mark mark = new Mark();
                mark.setEvaluatorStudent(evaluator);
                mark.setEvaluatedStudent(evaluatedStudent);
                mark.setAssessment(assessment);
                mark.setRubric(resolvedParentRubric);
                mark.setSubRubric(subRubric);
                mark.setRating(rating);
                mark.setMarkValue(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                mark.setClo(resolvedParentRubric.getClo() != null ? resolvedParentRubric.getClo() : Integer.valueOf(0));
                
                if (resolvedParentRubric.getMarks() != null && 
                    resolvedParentRubric.getMarks().compareTo(java.math.BigDecimal.ZERO) > 0 &&
                    subRubric.getMarks() != null && 
                    subRubric.getMarks().compareTo(java.math.BigDecimal.ZERO) > 0 &&
                    resolvedParentRubric.getCloMarks() != null) {
                    
                    double subRubricProportion = subRubric.getMarks()
                        .divide(resolvedParentRubric.getMarks(), 4, java.math.RoundingMode.HALF_UP)
                        .doubleValue();
                    
                    double cloMarksForSubRubric = resolvedParentRubric.getCloMarks() * subRubricProportion;
                    
                    java.math.BigDecimal ratingMarks = rating.getMarks() != null ? rating.getMarks() : java.math.BigDecimal.ZERO;
                    double achievementProportion = ratingMarks
                        .divide(subRubric.getMarks(), 4, java.math.RoundingMode.HALF_UP)
                        .doubleValue();
                    
                    double cloMarksAwarded = cloMarksForSubRubric * achievementProportion;
                    
                    mark.setCloMarks(cloMarksAwarded);
                } else {
                    mark.setCloMarks(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                }
                
                mark.setAssessmentType(assessmentType);
                mark.setStatus(Mark.SubmissionStatus.FINAL);
                
                marks.add(mark);
            }
        } catch (NumberFormatException e) {
        }
    }
    
    boolean hasRubrics = assessment.getRubrics().stream()
        .anyMatch(r -> r.getAssessmentTypes() != null && !r.getAssessmentTypes().equalsIgnoreCase("Group Assessment"));
        
    if (hasRubrics && marks.isEmpty()) {
        redirectAttributes.addFlashAttribute("error", 
            "Please select at least one rating before submitting!");
        return "redirect:/student/assessment/" + assessmentId + "/evaluate/" + studentId;
    }
    
    markService.saveAllMarks(marks);
    
    if (!commentTexts.isEmpty()) {
        if (isSelfAssessment) {
            commentService.submitSelfComments(evaluator, assessment, commentTexts);
        } else {
            commentService.submitPeerComments(evaluator, evaluatedStudent, assessment, commentTexts);
        }
    }
    
    if (!rubricComments.isEmpty()) {
        for (Map.Entry<Long, Map<Integer, String>> rubricEntry : rubricComments.entrySet()) {
            Long rubricId = rubricEntry.getKey();
            Map<Integer, String> comments = rubricEntry.getValue();
            
            Rubric rubric = rubricRepository.findById(rubricId)
                .orElseThrow(() -> new RuntimeException("Rubric not found: " + rubricId));
            
            AssessmentOwnership.requireRubric(assessment, rubric);
            
            for (Map.Entry<Integer, String> commentEntry : comments.entrySet()) {
                Integer commentIndex = commentEntry.getKey();
                String commentText = commentEntry.getValue();
                
                if (commentText == null || commentText.trim().isEmpty()) {
                    continue;
                }
                
                boolean isAnonymous = rubric.isRubricCommentAnonymous(commentIndex);
                
                AssessmentComment comment = new AssessmentComment();
                comment.setEvaluatorId(evaluator.getId());
                comment.setEvaluatorType(AssessmentComment.EvaluatorType.STUDENT);
                comment.setEvaluatorName(evaluator.getEmail());
                comment.setEvaluatedStudent(evaluatedStudent);
                comment.setAssessment(assessment);
                comment.setCommentText(HtmlSanitizerUtil.sanitizePlainText(commentText.trim()));
                comment.setAssessmentType(isSelfAssessment ? 
                    AssessmentComment.CommentAssessmentType.SELF : 
                    AssessmentComment.CommentAssessmentType.PEER);
                comment.setCommentIndex(commentIndex);
                comment.setRubricAssessmentType("Individual Assessment");
                comment.setRubricId(rubricId);
                comment.setCommentLabel(rubric.getRubricCommentLabel(commentIndex));
                
                String anonymousIdentifier = null;
                
                if (isSelfAssessment) {
                    anonymousIdentifier = "You (Self)";
                } else if (isAnonymous) {
                    anonymousIdentifier = commentService.getRubricAnonymousIdentifier(
                        evaluatedStudent, evaluator.getId(), assessment, rubricId, commentIndex);
                } else {
                    anonymousIdentifier = evaluator.getEmail();
                }
                
                comment.setAnonymousIdentifier(anonymousIdentifier);
                
                commentService.saveComment(comment);
            }
        }
    }
    
    redirectAttributes.addFlashAttribute("success", 
        "Assessment and comments submitted successfully!");
    return "redirect:/student/assessments";
}
    
    @GetMapping("/assessment/{assessmentId}/team-evaluate")
public String showTeamEvaluationForm(@PathVariable Long assessmentId,
                                      Model model,
                                      Principal principal,
                                      RedirectAttributes redirectAttributes) {
    
    Student evaluator = getCurrentStudent(principal);
    
    Assessment assessment = assessmentRepository.findById(assessmentId)
            .orElseThrow(() -> new RuntimeException("Assessment not found"));
    
    if (assessment.getCourse() == null || !isStudentEnrolledInCourse(evaluator, assessment.getCourse().getId())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to access this assessment.");
        return "redirect:/student/assessments";
    }

    if (!isAssessmentOpen(assessment)) {
        redirectAttributes.addFlashAttribute("error", 
            "This assessment is not currently open for evaluation.");
        return "redirect:/student/assessments";
    }

    StudentAssessmentAssignment assignment = getAssignmentForStudent(evaluator, assessment);
    if (assignment == null) {
        redirectAttributes.addFlashAttribute("error", "You are not assigned to this assessment.");
        return "redirect:/student/assessments";
    }
    if (!Boolean.TRUE.equals(assignment.getGroupAssessment())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to perform team/group assessment for this assessment.");
        return "redirect:/student/assessments";
    }
    
    List<Student> groupmates = getGroupmates(evaluator, assessment.getCourse().getId());
    if (groupmates.isEmpty()) {
        redirectAttributes.addFlashAttribute("error", "You must be in a group with at least one other student to submit team evaluation.");
        return "redirect:/student/assessments";
    }

    Student referencePeer = groupmates.get(0);
    
    List<Rubric> groupRubrics = assessment.getRubrics().stream()
        .filter(r -> r.getAssessmentTypes() != null && 
                     r.getAssessmentTypes().equalsIgnoreCase("Group Assessment"))
        .collect(Collectors.toList());
    
    if (groupRubrics.isEmpty()) {
        redirectAttributes.addFlashAttribute("error", 
            "This assessment has no group rubrics configured.");
        return "redirect:/student/assessments";
    }
    
    List<Mark> existingMarks = markRepository.findByEvaluatorStudentAndEvaluatedStudentAndAssessment(
        evaluator, referencePeer, assessment).stream()
        .filter(m -> "Group Assessment".equalsIgnoreCase(m.getAssessmentType()))
        .collect(Collectors.toList());
    
    boolean hasExistingEvaluation = !existingMarks.isEmpty();
    
    List<AssessmentComment> existingComments = commentService.getExistingComments(
        evaluator.getId(),
        AssessmentComment.EvaluatorType.STUDENT,
        referencePeer,
        assessment
    ).stream()
    .filter(c -> "Group Assessment".equalsIgnoreCase(c.getRubricAssessmentType()))
    .filter(c -> c.getRubricId() == null) 
    .sorted((c1, c2) -> Integer.compare(c1.getCommentIndex(), c2.getCommentIndex()))
    .collect(Collectors.toList());
    
    Map<Long, List<AssessmentComment>> existingRubricComments = new HashMap<>();
    for (Rubric rubric : groupRubrics) {
        if (rubric.getRubricCommentCount() != null && rubric.getRubricCommentCount() > 0) {
            List<AssessmentComment> rubricCommentsList = commentService.getExistingComments(
                evaluator.getId(),
                AssessmentComment.EvaluatorType.STUDENT,
                referencePeer,
                assessment
            ).stream()
            .filter(c -> c.getRubricId() != null && c.getRubricId().equals(rubric.getId()))
            .sorted((c1, c2) -> Integer.compare(c1.getCommentIndex(), c2.getCommentIndex()))
            .collect(Collectors.toList());
            
            existingRubricComments.put(rubric.getId(), rubricCommentsList);
        }
    }
    
    Map<Long, Mark> existingRubricMarksMap = existingMarks.stream()
            .filter(m -> m.getRubric() != null && m.getSubRubric() == null)
            .collect(Collectors.toMap(m -> m.getRubric().getId(), m -> m, (m1, m2) -> m1));
    
    Map<Long, Mark> existingSubRubricMarksMap = existingMarks.stream()
            .filter(m -> m.getSubRubric() != null)
            .collect(Collectors.toMap(m -> m.getSubRubric().getId(), m -> m, (m1, m2) -> m1));
    
    Deadline deadline = getAssessmentDeadline(assessment);
    
    model.addAttribute("assessment", assessment);
    model.addAttribute("rubrics", groupRubrics);
    model.addAttribute("evaluator", evaluator);
    model.addAttribute("evaluatedStudent", referencePeer);
    model.addAttribute("existingRubricMarks", existingRubricMarksMap);
    model.addAttribute("existingSubRubricMarks", existingSubRubricMarksMap);
    model.addAttribute("existingComments", existingComments);
    model.addAttribute("existingRubricComments", existingRubricComments); 
    model.addAttribute("hasExistingEvaluation", hasExistingEvaluation);
    model.addAttribute("isTeamEvaluation", true);
    model.addAttribute("isSelfAssessment", false);
    model.addAttribute("deadline", deadline);
    
    return "peer_assessment_form";
}

@PostMapping("/assessment/{assessmentId}/team-evaluate/submit")
@Transactional
public String submitTeamEvaluation(@PathVariable Long assessmentId,
                                    @RequestParam Map<String, String> formData,
                                    Principal principal,
                                    RedirectAttributes redirectAttributes) {
    
    Student evaluator = getCurrentStudent(principal);
    
    Assessment assessment = assessmentRepository.findById(assessmentId)
            .orElseThrow(() -> new RuntimeException("Assessment not found"));
    
    if (assessment.getCourse() == null || !isStudentEnrolledInCourse(evaluator, assessment.getCourse().getId())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to access this assessment.");
        return "redirect:/student/assessments";
    }

    if (!isAssessmentOpen(assessment)) {
        redirectAttributes.addFlashAttribute("error", 
            "This assessment has been closed. Submissions are no longer accepted.");
        return "redirect:/student/assessments";
    }

    StudentAssessmentAssignment assignment = getAssignmentForStudent(evaluator, assessment);
    if (assignment == null) {
        redirectAttributes.addFlashAttribute("error", "You are not assigned to this assessment.");
        return "redirect:/student/assessments";
    }
    if (!Boolean.TRUE.equals(assignment.getGroupAssessment())) {
        redirectAttributes.addFlashAttribute("error", "You are not authorized to perform team/group assessment for this assessment.");
        return "redirect:/student/assessments";
    }
    
    List<Student> groupmates = getGroupmates(evaluator, assessment.getCourse().getId());
    if (groupmates.isEmpty()) {
        redirectAttributes.addFlashAttribute("error", "You must be in a group with at least one other student.");
        return "redirect:/student/assessments";
    }
    
    List<String> commentTexts = new ArrayList<>();
    List<String> commentLabels = assessment.getGroupCommentLabels();
    
    if (commentLabels != null && !commentLabels.isEmpty()) {
        for (int i = 0; i < commentLabels.size(); i++) {
            int minLength = assessment.getGroupCommentMinLength(i);
            String commentKey = "comment_" + i;
            String commentText = formData.get(commentKey);
            
            if (commentText == null || commentText.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", 
                    "Comment " + (i + 1) + " is required!");
                return "redirect:/student/assessment/" + assessmentId + "/team-evaluate";
            }
            
            if (commentText.trim().length() < minLength) {
                redirectAttributes.addFlashAttribute("error", 
                    "Comment " + (i + 1) + " must be at least " + minLength + " characters!");
                return "redirect:/student/assessment/" + assessmentId + "/team-evaluate";
            }
            
            commentTexts.add(commentText.trim());
        }
    }
    
    Map<Long, Map<Integer, String>> rubricComments = extractRubricComments(formData, "");
    
    for (Student member : groupmates) {
        List<Mark> existingMarks = markRepository
            .findByEvaluatorStudentAndEvaluatedStudentAndAssessment(evaluator, member, assessment).stream()
            .filter(m -> "Group Assessment".equalsIgnoreCase(m.getAssessmentType()))
            .collect(Collectors.toList());
        
        if (!existingMarks.isEmpty()) {
            markRepository.deleteAll(existingMarks);
        }
        
        List<AssessmentComment> existingRubricComments = commentService.getExistingComments(
            evaluator.getId(),
            AssessmentComment.EvaluatorType.STUDENT,
            member,
            assessment
        ).stream()
        .filter(c -> c.getRubricId() != null && "Group Assessment".equalsIgnoreCase(c.getRubricAssessmentType()))
        .collect(Collectors.toList());
        
        if (!existingRubricComments.isEmpty()) {
            commentService.deleteComments(existingRubricComments);
        }
    }
    
    for (Student member : groupmates) {
        List<Mark> marks = new ArrayList<>();
        
        for (Map.Entry<String, String> entry : formData.entrySet()) {
            String paramName = entry.getKey();
            String paramValue = entry.getValue();
            
            if (paramName.startsWith("comment_") || 
                (paramName.startsWith("rubric_") && paramName.contains("_comment_"))) {
                continue;
            }
            
            try {
                if (paramName.startsWith("rubric_")) {
                    Long rubricId = Long.parseLong(paramName.substring("rubric_".length()));
                    Long ratingId = Long.parseLong(paramValue);
                    
                    Rubric rubric = rubricRepository.findById(rubricId)
                            .orElseThrow(() -> new RuntimeException("Rubric not found: " + rubricId));
                    
                    AssessmentOwnership.requireRubric(assessment, rubric);
                    Rating rating = ratingRepository.findById(ratingId)
                            .orElseThrow(() -> new RuntimeException("Rating not found: " + ratingId));
                    AssessmentOwnership.requireRating(assessment, rating);
                    
                    Mark mark = new Mark();
                    mark.setEvaluatorStudent(evaluator);
                    mark.setEvaluatedStudent(member);
                    mark.setAssessment(assessment);
                    mark.setRubric(rubric);
                    mark.setSubRubric(null);
                    mark.setRating(rating);
                    mark.setMarkValue(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                    mark.setClo(rubric.getClo());
                    mark.setCloMarks(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                    mark.setAssessmentType("Group Assessment");
                    mark.setStatus(Mark.SubmissionStatus.FINAL);
                    
                    marks.add(mark);
                }
                else if (paramName.startsWith("subRubric_")) {
                    Long subRubricId = Long.parseLong(paramName.substring("subRubric_".length()));
                    Long ratingId = Long.parseLong(paramValue);
                    
                    com.capstone.adproject.model.SubRubric subRubric = null;
                    Rubric parentRubric = null;
                    
                    for (Rubric r : assessment.getRubrics()) {
                        if (r.getSubRubrics() != null) {
                            for (com.capstone.adproject.model.SubRubric sr : r.getSubRubrics()) {
                                if (sr.getId().equals(subRubricId)) {
                                    subRubric = sr;
                                    parentRubric = r;
                                    break;
                                }
                            }
                        }
                        if (subRubric != null) break;
                    }
                    
                    if (subRubric == null) {
                        throw new RuntimeException("SubRubric not found: " + subRubricId);
                    }

                    if (parentRubric == null) {
                        throw new RuntimeException("Parent rubric not found for subRubric: " + subRubricId);
                    }
                    
                    Rating rating = ratingRepository.findById(ratingId)
                            .orElseThrow(() -> new RuntimeException("Rating not found: " + ratingId));
                    
                    AssessmentOwnership.requireRating(assessment, rating);
                    
                    Rubric resolvedParentRubric = parentRubric;

                    Mark mark = new Mark();
                    mark.setEvaluatorStudent(evaluator);
                    mark.setEvaluatedStudent(member);
                    mark.setAssessment(assessment);
                    mark.setRubric(resolvedParentRubric);
                    mark.setSubRubric(subRubric);
                    mark.setRating(rating);
                    mark.setMarkValue(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                    mark.setClo(resolvedParentRubric.getClo() != null ? resolvedParentRubric.getClo() : Integer.valueOf(0));
                    
                    if (resolvedParentRubric.getMarks() != null && 
                        resolvedParentRubric.getMarks().compareTo(java.math.BigDecimal.ZERO) > 0 &&
                        subRubric.getMarks() != null && 
                        subRubric.getMarks().compareTo(java.math.BigDecimal.ZERO) > 0 &&
                        resolvedParentRubric.getCloMarks() != null) {
                        
                        double subRubricProportion = subRubric.getMarks()
                            .divide(resolvedParentRubric.getMarks(), 4, java.math.RoundingMode.HALF_UP)
                            .doubleValue();
                        
                        double cloMarksForSubRubric = resolvedParentRubric.getCloMarks() * subRubricProportion;
                        
                        java.math.BigDecimal ratingMarks = rating.getMarks() != null ? rating.getMarks() : java.math.BigDecimal.ZERO;
                        double achievementProportion = ratingMarks
                            .divide(subRubric.getMarks(), 4, java.math.RoundingMode.HALF_UP)
                            .doubleValue();
                        
                        double cloMarksAwarded = cloMarksForSubRubric * achievementProportion;
                        
                        mark.setCloMarks(cloMarksAwarded);
                    } else {
                        mark.setCloMarks(rating.getMarks() != null ? rating.getMarks().doubleValue() : 0.0);
                    }
                    
                    mark.setAssessmentType("Group Assessment");
                    mark.setStatus(Mark.SubmissionStatus.FINAL);
                    
                    marks.add(mark);
                }
            } catch (NumberFormatException e) {
            }
        }

        boolean hasGroupRubrics = assessment.getRubrics().stream()
            .anyMatch(r -> r.getAssessmentTypes() != null
                && r.getAssessmentTypes().equalsIgnoreCase("Group Assessment"));
        if (hasGroupRubrics && marks.isEmpty()) {
            redirectAttributes.addFlashAttribute("error",
                "Please select at least one rating before submitting team evaluation!");
            return "redirect:/student/assessment/" + assessmentId + "/team-evaluate";
        }
        
        if (!marks.isEmpty()) {
            markService.saveAllMarks(marks);
        }

        if (!commentTexts.isEmpty()) {
            commentService.submitTeamComments(evaluator, member, assessment, commentTexts);
        }
    }

    if (!rubricComments.isEmpty()) {
        for (Student member : groupmates) {
            for (Map.Entry<Long, Map<Integer, String>> rubricEntry : rubricComments.entrySet()) {
                Long rubricId = rubricEntry.getKey();
                Map<Integer, String> comments = rubricEntry.getValue();
                
                Rubric rubric = rubricRepository.findById(rubricId)
                    .orElseThrow(() -> new RuntimeException("Rubric not found: " + rubricId));
                
                AssessmentOwnership.requireRubric(assessment, rubric);
                
                for (Map.Entry<Integer, String> commentEntry : comments.entrySet()) {
                    Integer commentIndex = commentEntry.getKey();
                    String commentText = commentEntry.getValue();
                    
                    if (commentText == null || commentText.trim().isEmpty()) {
                        continue;
                    }
                    
                    AssessmentComment comment = new AssessmentComment();
                    comment.setEvaluatorId(evaluator.getId());
                    comment.setEvaluatorType(AssessmentComment.EvaluatorType.STUDENT);
                    comment.setEvaluatorName(evaluator.getEmail());
                    comment.setEvaluatedStudent(member);
                    comment.setAssessment(assessment);
                    comment.setCommentText(HtmlSanitizerUtil.sanitizePlainText(commentText.trim()));
                    comment.setAssessmentType(AssessmentComment.CommentAssessmentType.TEAM);
                    comment.setCommentIndex(commentIndex);
                    comment.setRubricAssessmentType("Group Assessment");
                    comment.setRubricId(rubricId);
                    comment.setCommentLabel(rubric.getRubricCommentLabel(commentIndex));
                    
                    boolean isAnonymous = rubric.isRubricCommentAnonymous(commentIndex);
                    
                    if (isAnonymous) {
                        comment.setAnonymousIdentifier(commentService.getRubricAnonymousIdentifier(
                            member,
                            evaluator.getId(),
                            assessment,
                            rubricId,
                            commentIndex
                        ));
                    } else {
                        comment.setAnonymousIdentifier(evaluator.getEmail());
                    }
                    
                    commentService.saveComment(comment);
                }
            }
        }
    }
    
    redirectAttributes.addFlashAttribute("success", 
        "Team evaluation submitted successfully! All groupmates received the same marks.");
    return "redirect:/student/assessments";
}
    
   @GetMapping("/comments")
public String viewMyComments(Model model, Principal principal) {
    
    Student currentStudent = getCurrentStudent(principal);
    Long currentCourseId = resolveCurrentCourseId(currentStudent);
    
    Map<String, Object> commentsData = commentService.getCompiledCommentsForStudent(currentStudent, currentCourseId);
    
    @SuppressWarnings("unchecked")
    Map<String, Map<String, List<AssessmentComment>>> commentsByAssessment = 
        (Map<String, Map<String, List<AssessmentComment>>>) commentsData.get("commentsByAssessment");
    
    if (commentsByAssessment != null) {
        for (Map.Entry<String, Map<String, List<AssessmentComment>>> assessmentEntry : commentsByAssessment.entrySet()) {
            for (Map.Entry<String, List<AssessmentComment>> categoryEntry : assessmentEntry.getValue().entrySet()) {
                for (AssessmentComment comment : categoryEntry.getValue()) {
                    setCommentDisplayName(comment, currentStudent);
                }
            }
        }
    }
    
    Integer totalComments = (Integer) commentsData.get("totalComments");
    
    int peerCommentCount = 0;
    int lecturerCommentCount = 0;
    int supervisorCommentCount = 0;
    
    if (commentsByAssessment != null) {
        for (Map<String, List<AssessmentComment>> assessmentComments : commentsByAssessment.values()) {
            peerCommentCount += assessmentComments.getOrDefault("peer", List.of()).size();
            lecturerCommentCount += assessmentComments.getOrDefault("lecturer", List.of()).size();
            supervisorCommentCount += assessmentComments.getOrDefault("supervisor", List.of()).size();
        }
    }
    
    model.addAttribute("commentsByAssessment", commentsByAssessment);
    model.addAttribute("totalComments", totalComments);
    model.addAttribute("peerCommentCount", peerCommentCount);
    model.addAttribute("lecturerCommentCount", lecturerCommentCount);
    model.addAttribute("supervisorCommentCount", supervisorCommentCount);
    model.addAttribute("currentStudent", currentStudent);
    
    return "student_comments";
}
    
    @GetMapping("/assessment/{assessmentId}/results")
    public String viewAssessmentResults(@PathVariable Long assessmentId,
                                             Model model,
                                             Principal principal) {
        
        Student currentStudent = getCurrentStudent(principal);
        
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new RuntimeException("Assessment not found"));
        
        if (assessment.getCourse() == null || !isStudentEnrolledInCourse(currentStudent, assessment.getCourse().getId())) {
            return "redirect:/student/home";
        }
        
        List<Mark> receivedMarks = markRepository.findByEvaluatedStudentAndAssessment(currentStudent, assessment);
        
        Map<Rubric, Double> averageScores = receivedMarks.stream()
                .filter(m -> m.getRubric() != null)
                .collect(Collectors.groupingBy(Mark::getRubric,
                        Collectors.averagingDouble(Mark::getMarkValue)));
        
        Double totalMarks = markService.calculateTotalMarks(currentStudent, assessment);
        Map<Integer, Double> cloMarks = markService.calculateCloMarks(currentStudent, assessment);
        
        model.addAttribute("assessment", assessment);
        model.addAttribute("receivedMarks", receivedMarks);
        model.addAttribute("averageScores", averageScores);
        model.addAttribute("totalMarks", totalMarks);
        model.addAttribute("cloMarks", cloMarks);
        model.addAttribute("currentStudent", currentStudent);
        
        return "assessment_results";
    }

   private boolean isSafeAnonymousLabel(String label) {
    if (label == null || label.isBlank()) return false;
    String trimmed = label.trim();
    return trimmed.startsWith("Teammate ") || trimmed.equals("Teammate")
            || trimmed.startsWith("Peer ") || trimmed.equals("Peer")
            || trimmed.equals("Anonymous");
}

   private Boolean resolveLiveCommentAnonymity(AssessmentComment comment) {
    if (comment == null) return null;
    int idx = comment.getCommentIndex() != null ? comment.getCommentIndex() : 0;
    if (comment.getRubricId() != null) {
        return rubricRepository.findById(comment.getRubricId())
                .map(r -> r.isRubricCommentAnonymous(idx))
                .orElse(null);
    }
    Assessment assessment = comment.getAssessment();
    if (assessment != null && comment.getRubricAssessmentType() != null) {
        return assessment.getCommentsAnonymousForType(comment.getRubricAssessmentType(), idx);
    }
    return null;
}

   private void setCommentDisplayName(AssessmentComment comment, Student viewingStudent) {
    String anonymousId = comment.getAnonymousIdentifier();
    
    // For lecturers and supervisors
    if (comment.getEvaluatorType() == AssessmentComment.EvaluatorType.LECTURER || 
        comment.getEvaluatorType() == AssessmentComment.EvaluatorType.SUPERVISOR) {
        
        if ("Lecturer".equals(anonymousId) || "Assessor".equals(anonymousId) || "Supervisor".equals(anonymousId)) {
            comment.setDisplayName("Lecturer".equals(anonymousId) ? "Assessor" : anonymousId);
            return;
        }
        
        comment.setDisplayName(comment.getEvaluatorName() != null ? 
            comment.getEvaluatorName() : 
            (comment.getEvaluatorType() == AssessmentComment.EvaluatorType.LECTURER ? "Assessor" : "Supervisor"));
        return;
    }

    // Self-evaluation by the viewing student
    boolean isSelf = viewingStudent != null && viewingStudent.getId() != null
            && viewingStudent.getId().equals(comment.getEvaluatorId());
    if (isSelf) {
        if ("You (Team Evaluation)".equals(anonymousId)) {
            comment.setDisplayName("You (Team Evaluation)");
        } else {
            comment.setDisplayName("You (Self)");
        }
        return;
    }

    // Live anonymity resolution for student peer/team comments so toggling
    // anonymous ON/OFF after submissions takes effect immediately.
    Boolean liveAnonymous = resolveLiveCommentAnonymity(comment);
    if (Boolean.TRUE.equals(liveAnonymous)) {
        comment.setDisplayName(isSafeAnonymousLabel(anonymousId) ? anonymousId : "Teammate");
        return;
    }
    if (Boolean.FALSE.equals(liveAnonymous)) {
        setRealName(comment);
        return;
    }

    if (anonymousId != null && !anonymousId.isEmpty()) {
        comment.setDisplayName(anonymousId);
    } else {
        comment.setDisplayName("Anonymous");
    }
}

private void setRealName(AssessmentComment comment) {
    if (comment.getEvaluatorType() == AssessmentComment.EvaluatorType.STUDENT) {
        Student evaluatorStudent = studentRepository.findById(comment.getEvaluatorId()).orElse(null);
        if (evaluatorStudent != null) {
            comment.setDisplayName(evaluatorStudent.getEmail());
        } else {
            comment.setDisplayName("Unknown Student");
        }
    } else if (comment.getEvaluatorType() == AssessmentComment.EvaluatorType.LECTURER) {
        comment.setDisplayName(comment.getEvaluatorName() != null ? 
            comment.getEvaluatorName() : "Assessor");
    } else if (comment.getEvaluatorType() == AssessmentComment.EvaluatorType.SUPERVISOR) {
        comment.setDisplayName(comment.getEvaluatorName() != null ? 
            comment.getEvaluatorName() : "Supervisor");
    } else {
        comment.setDisplayName("Unknown");
    }
}
}