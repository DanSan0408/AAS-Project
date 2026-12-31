package com.capstone.adproject.controller;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import com.capstone.adproject.model.Assessment;
import com.capstone.adproject.model.AssessmentSubmission;
import com.capstone.adproject.model.SubmissionAnnotation;
import com.capstone.adproject.service.AssessmentSubmissionService;
import com.capstone.adproject.model.Deadline;
import com.capstone.adproject.model.Group;
import com.capstone.adproject.model.Lecturer;
import com.capstone.adproject.model.LecturerRubricAssignment;
import com.capstone.adproject.model.Rubric;
import com.capstone.adproject.model.Student;
import com.capstone.adproject.repositories.GroupRepository;
import com.capstone.adproject.repositories.LecturerGroupAssignmentRepository;
import com.capstone.adproject.repositories.LecturerRepository;
import com.capstone.adproject.repositories.LecturerRubricAssignmentRepository;
import com.capstone.adproject.repositories.LecturerStudentAssignmentRepository;
import com.capstone.adproject.repositories.StudentRepository;
import com.capstone.adproject.service.AdminService;
import com.capstone.adproject.service.CourseScopeService;
import com.capstone.adproject.service.DeadlineService;
import com.capstone.adproject.service.LecturerAssessmentService;
import com.capstone.adproject.service.RubricService;
import org.springframework.transaction.annotation.Transactional;

@Controller
@RequestMapping("/lecturer/assessments")
public class LecturerAssessmentController {

    private static final Logger logger = LoggerFactory.getLogger(LecturerAssessmentController.class);

    private final LecturerAssessmentService lecturerAssessmentService;
    private final RubricService rubricService;
    private final DeadlineService deadlineService;
    private final LecturerRepository lecturerRepository;
    private final LecturerGroupAssignmentRepository assignmentRepository;
    private final LecturerStudentAssignmentRepository studentAssignmentRepository;
    private final LecturerRubricAssignmentRepository rubricAssignmentRepository;
    private final GroupRepository groupRepository;
    private final AssessmentSubmissionService assessmentSubmissionService;
    private final StudentRepository studentRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.capstone.adproject.service.AssessmentProgressStreamService progressStreamService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CourseScopeService courseScopeService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AdminService adminService;

    public LecturerAssessmentController(
            LecturerAssessmentService lecturerAssessmentService,
            RubricService rubricService,
            DeadlineService deadlineService,
            LecturerRepository lecturerRepository,
            LecturerGroupAssignmentRepository assignmentRepository,
            LecturerStudentAssignmentRepository studentAssignmentRepository,
            LecturerRubricAssignmentRepository rubricAssignmentRepository,
            GroupRepository groupRepository,
            AssessmentSubmissionService assessmentSubmissionService,
            StudentRepository studentRepository) {
        this.lecturerAssessmentService = lecturerAssessmentService;
        this.rubricService = rubricService;
        this.deadlineService = deadlineService;
        this.lecturerRepository = lecturerRepository;
        this.assignmentRepository = assignmentRepository;
        this.studentAssignmentRepository = studentAssignmentRepository;
        this.rubricAssignmentRepository = rubricAssignmentRepository;
        this.groupRepository = groupRepository;
        this.assessmentSubmissionService = assessmentSubmissionService;
        this.studentRepository = studentRepository;
    }

    private Long resolveActiveCourseId() {
        if (courseScopeService == null) {
            return null;
        }
        Long activeCourseId = courseScopeService.getActiveCourseIdForCurrentUser();
        return activeCourseId != null && activeCourseId > 0 ? activeCourseId : null;
    }

    private Lecturer getCurrentLecturer(Authentication authentication) {
        String emailOrUsername = authentication.getName();
        Long activeCourseId = resolveActiveCourseId();
        return CourseScopeService.resolveLecturerForCourse(lecturerRepository, emailOrUsername, activeCourseId)
                .or(() -> CourseScopeService.resolveLecturersByIdentity(lecturerRepository, emailOrUsername).stream().findFirst())
                .orElseThrow(() -> new RuntimeException("Lecturer not found: " + emailOrUsername));
    }

    /**
     * An assessor can open an assessment only when they are assigned to it (by group, rubric or student). Belonging to
     * the course, or managing it as an admin, is not enough: admins use the admin pages, and assessors see only their own work.
     */
    private boolean lecturerCanAccessAssessment(Lecturer lecturer, Assessment assessment) {
        if (lecturer == null || assessment == null || assessment.getCourse() == null || assessment.getCourse().getId() == null) {
            return false;
        }
        return isLecturerAssignedToAssessment(lecturer, assessment);
    }

    private static boolean submissionBelongsTo(AssessmentSubmission submission, Assessment assessment) {
        if (submission == null || submission.getAssessment() == null || submission.getAssessment().getId() == null
                || assessment == null) {
            return false;
        }
        Long owner = submission.getAssessment().getId();
        Assessment effective = assessment.getEffectiveSubmissionAssessment();
        return owner.equals(assessment.getId()) || (effective != null && owner.equals(effective.getId()));
    }

    private boolean isLecturerAssignedToAssessment(Lecturer lecturer, Assessment assessment) {
        if (lecturer == null || assessment == null || assessment.getId() == null) {
            return false;
        }
        Long assessmentId = assessment.getId();
        if (assignmentRepository != null && assignmentRepository.findAssessmentsByLecturer(lecturer).stream().anyMatch(a -> assessmentId.equals(a.getId()))) {
            return true;
        }
        if (rubricAssignmentRepository != null && rubricAssignmentRepository.findAssessmentsByLecturer(lecturer).stream().anyMatch(a -> assessmentId.equals(a.getId()))) {
            return true;
        }
        if (studentAssignmentRepository != null && studentAssignmentRepository.findAssessmentsByLecturer(lecturer).stream().anyMatch(a -> assessmentId.equals(a.getId()))) {
            return true;
        }
        return false;
    }

    @GetMapping
    public String showAssessments(Model model, Authentication authentication) {
        Lecturer lecturer = getCurrentLecturer(authentication);
        Long targetCourseId = resolveActiveCourseId();
        if (targetCourseId == null && lecturer.getCourse() != null) {
            targetCourseId = lecturer.getCourse().getId();
        }
        final Long scopedCourseId = targetCourseId;
        
        List<Assessment> assignedAssessments = assignmentRepository.findAssessmentsByLecturer(lecturer);
        List<Assessment> rubricAssessments = rubricAssignmentRepository.findAssessmentsByLecturer(lecturer);
        List<Assessment> studentAssessments = studentAssignmentRepository.findAssessmentsByLecturer(lecturer);
        Set<Long> studentAssessmentIds = studentAssessments.stream()
            .filter(a -> scopedCourseId == null || (a.getCourse() != null && scopedCourseId.equals(a.getCourse().getId())))
            .map(Assessment::getId)
            .collect(Collectors.toSet());
        
        Set<Assessment> combinedAssessments = new HashSet<>();
        combinedAssessments.addAll(assignedAssessments);
        combinedAssessments.addAll(rubricAssessments);
        combinedAssessments.addAll(studentAssessments);
        List<Assessment> uniqueAssessments = combinedAssessments.stream()
            .filter(a -> scopedCourseId == null || (a.getCourse() != null && scopedCourseId.equals(a.getCourse().getId())))
            .collect(Collectors.toList());

        Map<Long, String> assessmentLaunchModes = new HashMap<>();
        for (Assessment assessment : uniqueAssessments) {
            if (studentAssessmentIds.contains(assessment.getId())) {
                assessmentLaunchModes.put(assessment.getId(), "STUDENT");
            } else {
                assessmentLaunchModes.put(assessment.getId(), "GROUP");
            }
        }
        
        LocalDateTime now = LocalDateTime.now();
        List<Assessment> visibleAssessments = uniqueAssessments.stream().filter(assessment -> {
            List<Deadline> deadlines = deadlineService.getDeadlinesByAssessmentId(assessment.getId()).stream()
                .filter(d -> d.getAssessorType() == null 
                          || "LECTURER".equalsIgnoreCase(d.getAssessorType()) 
                          || "GENERAL".equalsIgnoreCase(d.getAssessorType()) 
                          || "SUPERVISOR".equalsIgnoreCase(d.getAssessorType()))
                .collect(Collectors.toList());
            
            if (deadlines.isEmpty()) {
                return true;
            }
            
            return deadlines.stream().anyMatch(d -> {
                if (d.getDate() == null) return true;
                LocalDateTime endDate = d.getDate().toInstant()
                    .atZone(ZoneId.systemDefault()).toLocalDateTime();
                return now.isBefore(endDate.plusDays(3));
            });
        }).collect(Collectors.toList());

        List<Long> openAssessmentIds = visibleAssessments.stream()
            .filter(assessment -> {
                List<Deadline> deadlines = deadlineService.getDeadlinesByAssessmentId(assessment.getId()).stream()
                    .filter(d -> d.getAssessorType() == null 
                              || "LECTURER".equalsIgnoreCase(d.getAssessorType()) 
                              || "GENERAL".equalsIgnoreCase(d.getAssessorType()) 
                              || "SUPERVISOR".equalsIgnoreCase(d.getAssessorType()))
                    .collect(Collectors.toList());
                
                return deadlines.stream().anyMatch(d -> {
                    if (d.getDate() == null) return true;
                    LocalDateTime openDate = d.getOpenDate() != null ? 
                        d.getOpenDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime() : 
                        LocalDateTime.MIN;
                    LocalDateTime endDate = d.getDate().toInstant()
                        .atZone(ZoneId.systemDefault()).toLocalDateTime();
                    return now.isAfter(openDate) && now.isBefore(endDate);
                });
            })
            .map(Assessment::getId)
            .collect(Collectors.toList());
        
        List<Assessment> sortedAssessments = visibleAssessments.stream()
            .sorted((a1, a2) -> {
                boolean isOpen1 = openAssessmentIds.contains(a1.getId());
                boolean isOpen2 = openAssessmentIds.contains(a2.getId());
                if (isOpen1 && !isOpen2) return -1;
                if (!isOpen1 && isOpen2) return 1;
                return 0;
            })
            .collect(Collectors.toList());

        model.addAttribute("assessments", sortedAssessments);
        model.addAttribute("openAssessmentIds", openAssessmentIds);
        model.addAttribute("assessmentLaunchModes", assessmentLaunchModes);
        
        return "lecturer_assessments";
    }

    @GetMapping("/{assessmentId}/select-group")
    public String showGroupSelection(
            @PathVariable("assessmentId") Long assessmentId,
            Model model,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        Lecturer lecturer = getCurrentLecturer(authentication);
        Assessment assessment = rubricService.findAssessmentById(assessmentId);
        if (!lecturerCanAccessAssessment(lecturer, assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "You are not authorized to access this assessment for the active course.");
            return "redirect:/lecturer/assessments";
        }
        
        List<Deadline> lecturerDeadlines = deadlineService.getDeadlinesByAssessmentId(assessmentId).stream()
            .filter(d -> d.getAssessorType() == null 
                      || "LECTURER".equalsIgnoreCase(d.getAssessorType()) 
                      || "GENERAL".equalsIgnoreCase(d.getAssessorType()) 
                      || "SUPERVISOR".equalsIgnoreCase(d.getAssessorType()))
            .collect(Collectors.toList());
        
        if (lecturerDeadlines.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", 
                "This assessment has not been opened by the admin yet.");
            return "redirect:/lecturer/assessments";
        }
        
        LocalDateTime now = LocalDateTime.now();
        boolean isOpen = lecturerDeadlines.stream()
            .anyMatch(d -> {
                LocalDateTime openDate = d.getOpenDate() != null ? 
                    d.getOpenDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime() : 
                    LocalDateTime.MIN;
                LocalDateTime endDate = d.getDate().toInstant()
                    .atZone(ZoneId.systemDefault()).toLocalDateTime();
                return now.isAfter(openDate) && now.isBefore(endDate);
            });
        
        if (!isOpen) {
            redirectAttributes.addFlashAttribute("errorMessage", 
                "This assessment is not currently open for evaluation.");
            return "redirect:/lecturer/assessments";
        }
        
        List<Group> assignedGroups = assignmentRepository.findGroupsByLecturerAndAssessment(lecturer, assessment);
        
        boolean hasRubricAssignment = rubricAssignmentRepository.existsByLecturerAndAssessment(lecturer, assessment);
        if (hasRubricAssignment) {
            List<Group> allGroupsWithStudents = groupRepository.findAllWithStudentsByCourseId(assessment.getCourse().getId());
            Set<Group> combinedGroups = new HashSet<>(assignedGroups);
            combinedGroups.addAll(allGroupsWithStudents);
            assignedGroups = new ArrayList<>(combinedGroups);
        }
        
        if (assignedGroups.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", 
                "You have no groups assigned for this assessment.");
            return "redirect:/lecturer/assessments";
        }
        
        Map<Long, String> groupEvaluationStatus = new HashMap<>();
        for (Group group : assignedGroups) {
            String status = lecturerAssessmentService.getGroupEvaluationStatus(
                assessment, lecturer, group.getId());
            groupEvaluationStatus.put(group.getId(), status);
        }
        
        Map<Long, AssessmentSubmission> groupSubmissions = assessmentSubmissionService.getGroupSubmissionsMap(assessment);

        model.addAttribute("assessment", assessment);
        model.addAttribute("assignedGroups", assignedGroups);
        model.addAttribute("groupEvaluationStatus", groupEvaluationStatus);
        model.addAttribute("groupSubmissions", groupSubmissions);

        return "lecturer_select_group";
    }

    @GetMapping("/{assessmentId}/select-student")
    public String showStudentSelection(
            @PathVariable("assessmentId") Long assessmentId,
            Model model,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        Lecturer lecturer = getCurrentLecturer(authentication);
        Assessment assessment = rubricService.findAssessmentById(assessmentId);
        if (!lecturerCanAccessAssessment(lecturer, assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "You are not authorized to access this assessment for the active course.");
            return "redirect:/lecturer/assessments";
        }

        List<Deadline> lecturerDeadlines = deadlineService.getDeadlinesByAssessmentId(assessmentId).stream()
            .filter(d -> d.getAssessorType() == null 
                      || "LECTURER".equalsIgnoreCase(d.getAssessorType()) 
                      || "GENERAL".equalsIgnoreCase(d.getAssessorType()) 
                      || "SUPERVISOR".equalsIgnoreCase(d.getAssessorType()))
            .collect(Collectors.toList());

        if (lecturerDeadlines.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "This assessment has not been opened by the admin yet.");
            return "redirect:/lecturer/assessments";
        }

        LocalDateTime now = LocalDateTime.now();
        boolean isOpen = lecturerDeadlines.stream()
            .anyMatch(d -> {
                LocalDateTime openDate = d.getOpenDate() != null ?
                    d.getOpenDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime() :
                    LocalDateTime.MIN;
                LocalDateTime endDate = d.getDate().toInstant()
                    .atZone(ZoneId.systemDefault()).toLocalDateTime();
                return now.isAfter(openDate) && now.isBefore(endDate);
            });

        if (!isOpen) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "This assessment is not currently open for evaluation.");
            return "redirect:/lecturer/assessments";
        }

        List<Student> assignedStudents = new ArrayList<>(studentAssignmentRepository.findStudentsByLecturerAndAssessment(lecturer, assessment));

        // Sort alphabetically by username (fallback to email)
        assignedStudents.sort((s1, s2) -> {
            String name1 = (s1.getUsername() != null && !s1.getUsername().trim().isEmpty()) ? s1.getUsername().trim() : (s1.getEmail() != null ? s1.getEmail() : "");
            String name2 = (s2.getUsername() != null && !s2.getUsername().trim().isEmpty()) ? s2.getUsername().trim() : (s2.getEmail() != null ? s2.getEmail() : "");
            return name1.compareToIgnoreCase(name2);
        });

        if (assignedStudents.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "You have no students assigned for this assessment.");
            return "redirect:/lecturer/assessments";
        }

        Map<Long, String> studentEvaluationStatus = new HashMap<>();
        for (Student student : assignedStudents) {
            String status = lecturerAssessmentService.getStudentEvaluationStatus(
                assessment, lecturer, student.getId());
            studentEvaluationStatus.put(student.getId(), status);
        }

        Map<Long, AssessmentSubmission> studentSubmissions = assessmentSubmissionService.getStudentSubmissionsMap(assessment);

        model.addAttribute("assessment", assessment);
        model.addAttribute("assignedStudents", assignedStudents);
        model.addAttribute("studentGroupMap", adminService != null ? adminService.getStudentGroupMapForActiveCourse(assignedStudents) : Collections.emptyMap());
        model.addAttribute("studentEvaluationStatus", studentEvaluationStatus);
        model.addAttribute("studentSubmissions", studentSubmissions);

        return "lecturer_select_student";
    }

    @GetMapping("/{assessmentId}/evaluate")
    public String showCombinedEvaluationForm(
            @PathVariable("assessmentId") Long assessmentId,
            @RequestParam(value = "groupId", required = false) Long groupId,
            @RequestParam(value = "studentId", required = false) Long studentId,
            @RequestParam(value = "confirmReevaluation", required = false) Boolean confirmReevaluation,
            Model model,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        Assessment assessment = rubricService.findAssessmentById(assessmentId);
        Lecturer lecturer = getCurrentLecturer(authentication);
        if (!lecturerCanAccessAssessment(lecturer, assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "You are not authorized to evaluate this assessment.");
            return "redirect:/lecturer/assessments";
        }

        boolean isStudentTarget = studentId != null;
        Group selectedGroup;
        List<Student> targetStudents;
        List<Rubric> groupRubrics;
        List<Rubric> individualRubrics;
        Map<String, Long> existingGroupMarks = new HashMap<>();
        Map<Integer, String> existingGroupComments = new HashMap<>();
        Map<Long, Map<String, Long>> existingIndividualMarks = new HashMap<>();
        Map<Long, Map<Integer, String>> existingIndividualComments = new HashMap<>();
        Map<Long, Map<Integer, String>> existingGroupRubricComments = new HashMap<>();
        Map<Long, Map<Long, Map<Integer, String>>> existingIndividualRubricComments = new HashMap<>();

        if (isStudentTarget) {
            List<Student> assignedStudents = studentAssignmentRepository.findStudentsByLecturerAndAssessment(lecturer, assessment);
            Student selectedStudent = assignedStudents.stream()
                .filter(student -> student.getId().equals(studentId))
                .findFirst()
                .orElse(null);

            if (selectedStudent == null) {
                redirectAttributes.addFlashAttribute("errorMessage",
                    "You are not assigned to evaluate this student.");
                return "redirect:/lecturer/assessments/" + assessmentId + "/select-student";
            }

            String evaluationStatus = lecturerAssessmentService.getStudentEvaluationStatus(
                assessment, lecturer, studentId);

            targetStudents = List.of(selectedStudent);
            selectedGroup = new Group();
            selectedGroup.setId(selectedStudent.getId());
            selectedGroup.setGroupName(selectedStudent.getEmail());

            groupRubrics = assessment.getRubrics().stream()
                .filter(r -> r.getAssessmentTypes() != null &&
                             r.getAssessmentTypes().equalsIgnoreCase("Group Assessment"))
                .collect(Collectors.toList());

            individualRubrics = assessment.getRubrics().stream()
                .filter(r -> r.getAssessmentTypes() != null &&
                             r.getAssessmentTypes().equalsIgnoreCase("Individual Assessment"))
                .collect(Collectors.toList());

            if (!"not_started".equals(evaluationStatus) && !targetStudents.isEmpty()) {
                Student sampleStudent = targetStudents.get(0);

                existingGroupMarks = lecturerAssessmentService.getExistingMarks(
                    assessment, lecturer, sampleStudent, "Group Assessment");
                existingGroupComments = lecturerAssessmentService.getExistingComments(
                    assessment, lecturer, sampleStudent, "Group Assessment");

                for (Rubric rubric : groupRubrics) {
                    if (rubric.getRubricCommentCount() != null && rubric.getRubricCommentCount() > 0) {
                        Map<Integer, String> rubricComments = lecturerAssessmentService.getExistingRubricComments(
                            assessment, lecturer, sampleStudent, rubric.getId());
                        existingGroupRubricComments.put(rubric.getId(), rubricComments);
                    }
                }

                Map<String, Long> studentMarks = lecturerAssessmentService.getExistingMarks(
                    assessment, lecturer, sampleStudent, "Individual Assessment");
                Map<Integer, String> studentComments = lecturerAssessmentService.getExistingComments(
                    assessment, lecturer, sampleStudent, "Individual Assessment");
                existingIndividualMarks.put(sampleStudent.getId(), studentMarks);
                existingIndividualComments.put(sampleStudent.getId(), studentComments);

                Map<Long, Map<Integer, String>> studentRubricComments = new HashMap<>();
                for (Rubric rubric : individualRubrics) {
                    if (rubric.getRubricCommentCount() != null && rubric.getRubricCommentCount() > 0) {
                        Map<Integer, String> rubricComments = lecturerAssessmentService.getExistingRubricComments(
                            assessment, lecturer, sampleStudent, rubric.getId());
                        studentRubricComments.put(rubric.getId(), rubricComments);
                    }
                }
                existingIndividualRubricComments.put(sampleStudent.getId(), studentRubricComments);
            }

            AssessmentSubmission submission = null;
            if (Boolean.TRUE.equals(assessment.getRequiresSubmission()) && !targetStudents.isEmpty()) {
                submission = assessmentSubmissionService.getSubmissionForTarget(assessment, null, targetStudents.get(0)).orElse(null);
            }

            model.addAttribute("assessment", assessment);
            model.addAttribute("selectedGroup", selectedGroup);
            model.addAttribute("groupStudents", targetStudents);
            model.addAttribute("groupRubrics", groupRubrics);
            model.addAttribute("individualRubrics", individualRubrics);
            model.addAttribute("existingGroupMarks", existingGroupMarks);
            model.addAttribute("existingGroupComments", existingGroupComments);
            model.addAttribute("existingIndividualMarks", existingIndividualMarks);
            model.addAttribute("existingIndividualComments", existingIndividualComments);
            model.addAttribute("existingGroupRubricComments", existingGroupRubricComments);
            model.addAttribute("existingIndividualRubricComments", existingIndividualRubricComments);
            model.addAttribute("isAssignedToGroup", true);
            model.addAttribute("isStudentTarget", true);
            model.addAttribute("submission", submission);

            return "lecturer_combined_evaluation_form";
        }

        List<Group> assignedGroups = assignmentRepository.findGroupsByLecturerAndAssessment(lecturer, assessment);

        boolean hasRubricAssignment = rubricAssignmentRepository.existsByLecturerAndAssessment(lecturer, assessment);
        if (hasRubricAssignment) {
            List<Group> allGroupsWithStudents = groupRepository.findAllWithStudentsByCourseId(assessment.getCourse().getId());
            Set<Group> combinedGroups = new HashSet<>(assignedGroups);
            combinedGroups.addAll(allGroupsWithStudents);
            assignedGroups = new ArrayList<>(combinedGroups);
        }

        Group targetGroup = assignedGroups.stream()
            .filter(g -> g.getId().equals(groupId))
            .findFirst()
            .orElse(null);

        if (targetGroup == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "You are not assigned to evaluate this group.");
            return "redirect:/lecturer/assessments/" + assessmentId + "/select-group";
        }

        String evaluationStatus = lecturerAssessmentService.getGroupEvaluationStatus(
            assessment, lecturer, groupId);

        boolean isComplete = "completed".equals(evaluationStatus);

        if (isComplete && (confirmReevaluation == null || !confirmReevaluation)) {
            model.addAttribute("assessment", assessment);
            model.addAttribute("selectedGroup", targetGroup);
            model.addAttribute("showReevaluationWarning", true);
            return "lecturer_reevaluation_warning_combined";
        }

        boolean isAssignedToGroup = assignmentRepository.existsByAssessmentAndGroupAndLecturer(assessment, targetGroup, lecturer);

        List<LecturerRubricAssignment> rubricAssignments = rubricAssignmentRepository.findByLecturerAndAssessment(lecturer, assessment);
        Set<Long> allowedRubricIds = rubricAssignments.stream()
            .map(a -> a.getRubric().getId())
            .collect(Collectors.toSet());

        groupRubrics = assessment.getRubrics().stream()
            .filter(r -> r.getAssessmentTypes() != null &&
                        r.getAssessmentTypes().equalsIgnoreCase("Group Assessment"))
            .filter(r -> isAssignedToGroup || allowedRubricIds.contains(r.getId()))
            .collect(Collectors.toList());

        individualRubrics = assessment.getRubrics().stream()
            .filter(r -> r.getAssessmentTypes() != null &&
                        r.getAssessmentTypes().equalsIgnoreCase("Individual Assessment"))
            .filter(r -> isAssignedToGroup || allowedRubricIds.contains(r.getId()))
            .collect(Collectors.toList());

        targetStudents = lecturerAssessmentService.getStudentsByGroup(groupId);

        if (!"not_started".equals(evaluationStatus) && !targetStudents.isEmpty()) {
            Student sampleStudent = targetStudents.get(0);

            existingGroupMarks = lecturerAssessmentService.getExistingMarks(
                assessment, lecturer, sampleStudent, "Group Assessment");
            existingGroupComments = lecturerAssessmentService.getExistingComments(
                assessment, lecturer, sampleStudent, "Group Assessment");

            for (Rubric rubric : groupRubrics) {
                if (rubric.getRubricCommentCount() != null && rubric.getRubricCommentCount() > 0) {
                    Map<Integer, String> rubricComments = lecturerAssessmentService.getExistingRubricComments(
                        assessment, lecturer, sampleStudent, rubric.getId());
                    existingGroupRubricComments.put(rubric.getId(), rubricComments);
                }
            }

            for (Student student : targetStudents) {
                Map<String, Long> studentMarks = lecturerAssessmentService.getExistingMarks(
                    assessment, lecturer, student, "Individual Assessment");
                Map<Integer, String> studentComments = lecturerAssessmentService.getExistingComments(
                    assessment, lecturer, student, "Individual Assessment");

                existingIndividualMarks.put(student.getId(), studentMarks);
                existingIndividualComments.put(student.getId(), studentComments);

                Map<Long, Map<Integer, String>> studentRubricComments = new HashMap<>();
                for (Rubric rubric : individualRubrics) {
                    if (rubric.getRubricCommentCount() != null && rubric.getRubricCommentCount() > 0) {
                        Map<Integer, String> rubricComments = lecturerAssessmentService.getExistingRubricComments(
                            assessment, lecturer, student, rubric.getId());
                        studentRubricComments.put(rubric.getId(), rubricComments);
                    }
                }
                existingIndividualRubricComments.put(student.getId(), studentRubricComments);
            }
        }

        AssessmentSubmission submission = null;
        if (Boolean.TRUE.equals(assessment.getRequiresSubmission()) && targetGroup != null) {
            submission = assessmentSubmissionService.getSubmissionForTarget(assessment, targetGroup, null).orElse(null);
        }

        model.addAttribute("assessment", assessment);
        model.addAttribute("selectedGroup", targetGroup);
        model.addAttribute("groupStudents", targetStudents);
        model.addAttribute("groupRubrics", groupRubrics);
        model.addAttribute("individualRubrics", individualRubrics);
        model.addAttribute("existingGroupMarks", existingGroupMarks);
        model.addAttribute("existingGroupComments", existingGroupComments);
        model.addAttribute("existingIndividualMarks", existingIndividualMarks);
        model.addAttribute("existingIndividualComments", existingIndividualComments);
        model.addAttribute("existingGroupRubricComments", existingGroupRubricComments);
        model.addAttribute("existingIndividualRubricComments", existingIndividualRubricComments);
        model.addAttribute("isAssignedToGroup", isAssignedToGroup);
        model.addAttribute("isStudentTarget", false);
        model.addAttribute("submission", submission);

        return "lecturer_combined_evaluation_form";
    }

    @PostMapping("/{assessmentId}/submit")
    public String submitCombinedEvaluation(
            @PathVariable("assessmentId") Long assessmentId,
            @RequestParam(value = "groupId", required = false) Long groupId,
            @RequestParam(value = "studentId", required = false) Long studentId,
            @RequestParam(value = "action", defaultValue = "save") String action,
            @RequestParam Map<String, String> allParams,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        Lecturer lecturer = getCurrentLecturer(authentication);

        try {
            Assessment assessment = rubricService.findAssessmentById(assessmentId);
            if (!lecturerCanAccessAssessment(lecturer, assessment)) {
                redirectAttributes.addFlashAttribute("errorMessage",
                    "You are not authorized to submit evaluations for this assessment.");
                return "redirect:/lecturer/assessments";
            }
            boolean isStudentTarget = studentId != null;

            // 1. Persist report doodle annotations if provided in form submission (supports both student & group evaluation modes)
            String doodlesPayload = allParams.get("submissionDoodlesPayload");
            if (doodlesPayload != null && !doodlesPayload.isBlank()) {
                try {
                    AssessmentSubmission sub = null;
                    if (allParams.containsKey("submissionId") && !allParams.get("submissionId").isBlank()) {
                        try {
                            Long subId = Long.parseLong(allParams.get("submissionId"));
                            sub = assessmentSubmissionService.getSubmissionById(subId).orElse(null);
                        } catch (NumberFormatException ignored) {}
                        // The id comes from the form: only accept a submission that belongs to this assessment (or its shared source).
                        if (sub != null && !submissionBelongsTo(sub, assessment)) {
                            logger.warn("Ignoring doodles for submission {}: it does not belong to assessment {}", sub.getId(), assessmentId);
                            sub = null;
                        }
                    }
                    if (sub == null) {
                        Group grp = groupId != null ? groupRepository.findById(groupId).orElse(null) : null;
                        Student std = studentId != null ? studentRepository.findById(studentId).orElse(null) : null;
                        sub = assessmentSubmissionService.getSubmissionForTarget(assessment, grp, std).orElse(null);
                    }

                    if (sub != null) {
                        assessmentSubmissionService.saveAllAnnotationsFromJson(sub, lecturer, doodlesPayload);
                        logger.info("Successfully persisted doodle annotations for submission ID {} during evaluation submit", sub.getId());
                    } else {
                        logger.warn("Could not find submission to persist doodles for assessment ID {} (groupId: {}, studentId: {})",
                                assessmentId, groupId, studentId);
                    }
                } catch (Throwable annotEx) {
                    logger.warn("Could not persist doodlesPayload during evaluation submit", annotEx);
                }
            }

            if (isStudentTarget) {
                List<Student> assignedStudents = studentAssignmentRepository.findStudentsByLecturerAndAssessment(lecturer, assessment);
                Student selectedStudent = assignedStudents.stream()
                    .filter(student -> student.getId().equals(studentId))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("Student not found"));

                Map<String, String> groupScores = allParams.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("group_subRubric_") ||
                                    entry.getKey().startsWith("group_rubric_"))
                    .filter(entry -> !entry.getKey().contains("_comment_"))
                    .collect(Collectors.toMap(
                        e -> e.getKey().substring(6),
                        Map.Entry::getValue));

                Map<Integer, String> groupComments = new HashMap<>();
                for (Map.Entry<String, String> entry : allParams.entrySet()) {
                    if (entry.getKey().startsWith("group_comment_")) {
                        try {
                            int index = Integer.parseInt(entry.getKey().substring(14));
                            groupComments.put(index, entry.getValue());
                        } catch (NumberFormatException e) {
                        }
                    }
                }

                Map<Long, Map<Integer, String>> groupRubricComments = new HashMap<>();
                for (Map.Entry<String, String> entry : allParams.entrySet()) {
                    if (entry.getKey().startsWith("group_rubric_") && entry.getKey().contains("_comment_")) {
                        try {
                            String key = entry.getKey().substring(13);
                            String[] parts = key.split("_comment_");
                            if (parts.length == 2) {
                                Long rubricId = Long.parseLong(parts[0]);
                                Integer commentIndex = Integer.parseInt(parts[1]);

                                groupRubricComments.computeIfAbsent(rubricId, k -> new HashMap<>())
                                    .put(commentIndex, entry.getValue());
                            }
                        } catch (NumberFormatException e) {
                        }
                    }
                }

                if (!groupScores.isEmpty() || !groupComments.isEmpty() || !groupRubricComments.isEmpty()) {
                    lecturerAssessmentService.saveEvaluationScores(
                        assessmentId,
                        lecturer.getId(),
                        lecturer.getEmail(),
                        selectedStudent.getId(),
                        false,
                        "Group Assessment",
                        groupScores,
                        groupComments,
                        groupRubricComments,
                        "save".equalsIgnoreCase(action)
                    );
                }

                Map<String, String> studentScores = allParams.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("student_" + studentId + "_subRubric_") ||
                                    entry.getKey().startsWith("student_" + studentId + "_rubric_"))
                    .filter(entry -> !entry.getKey().contains("_comment_"))
                    .collect(Collectors.toMap(
                        e -> e.getKey().substring(("student_" + studentId + "_").length()),
                        Map.Entry::getValue));

                Map<Integer, String> studentComments = new HashMap<>();
                String studentPrefix = "student_" + studentId + "_";
                for (Map.Entry<String, String> entry : allParams.entrySet()) {
                    if (entry.getKey().startsWith(studentPrefix + "comment_")) {
                        try {
                            int index = Integer.parseInt(entry.getKey().substring((studentPrefix + "comment_").length()));
                            studentComments.put(index, entry.getValue());
                        } catch (NumberFormatException e) {
                        }
                    }
                }

                Map<Long, Map<Integer, String>> studentRubricComments = new HashMap<>();
                for (Map.Entry<String, String> entry : allParams.entrySet()) {
                    if (entry.getKey().startsWith(studentPrefix + "rubric_") &&
                        entry.getKey().contains("_comment_")) {
                        try {
                            String key = entry.getKey().substring(studentPrefix.length() + 7);
                            String[] parts = key.split("_comment_");
                            if (parts.length == 2) {
                                Long rubricId = Long.parseLong(parts[0]);
                                Integer commentIndex = Integer.parseInt(parts[1]);

                                studentRubricComments.computeIfAbsent(rubricId, k -> new HashMap<>())
                                    .put(commentIndex, entry.getValue());
                            }
                        } catch (NumberFormatException e) {
                        }
                    }
                }

                if (!studentScores.isEmpty() || !studentComments.isEmpty() || !studentRubricComments.isEmpty()) {
                    lecturerAssessmentService.saveEvaluationScores(
                        assessmentId,
                        lecturer.getId(),
                        lecturer.getEmail(),
                        selectedStudent.getId(),
                        false,
                        "Individual Assessment",
                        studentScores,
                        studentComments,
                        studentRubricComments,
                        "save".equalsIgnoreCase(action)
                    );
                }

                if ("save".equalsIgnoreCase(action)) {
                    redirectAttributes.addFlashAttribute("successMessage",
                        "✓ Progress saved. You can continue this evaluation later.");
                    if (progressStreamService != null) {
                        try {
                            progressStreamService.broadcastProgress(assessmentId);
                        } catch (Exception ex) {
                            logger.debug("Failed to broadcast SSE progress for assessment {}", assessmentId, ex);
                        }
                    }
                    return "redirect:/lecturer/assessments/" + assessmentId
                        + "/evaluate?studentId=" + selectedStudent.getId();
                }

                boolean isComplete = lecturerAssessmentService.isStudentEvaluationComplete(
                    assessment, lecturer, selectedStudent.getId());

                if ("submit".equalsIgnoreCase(action) && !isComplete) {
                    redirectAttributes.addFlashAttribute("errorMessage",
                        "Please complete all required marks and comments before submitting.");
                    return "redirect:/lecturer/assessments/" + assessmentId
                        + "/evaluate?studentId=" + selectedStudent.getId();
                }

                if (isComplete) {
                    redirectAttributes.addFlashAttribute("successMessage",
                        "✓ Evaluation completed successfully for the selected student!");
                } else {
                    redirectAttributes.addFlashAttribute("successMessage",
                        "✓ Progress saved! Your evaluation is incomplete. Please complete all rubrics and comments to finish.");
                }

                return "redirect:/lecturer/assessments/" + assessmentId + "/select-student";
            }

            Group selectedGroup = groupRepository.findById(groupId).orElseThrow(() -> new RuntimeException("Group not found"));
            boolean isAssignedToGroup = assignmentRepository.existsByAssessmentAndGroupAndLecturer(assessment, selectedGroup, lecturer);
            boolean hasRubricAssignment = rubricAssignmentRepository.existsByLecturerAndAssessment(lecturer, assessment);

            if (!isAssignedToGroup && !hasRubricAssignment) {
                redirectAttributes.addFlashAttribute("errorMessage", "Not authorized to evaluate this group.");
                return "redirect:/lecturer/assessments";
            }

            List<Student> groupStudents = lecturerAssessmentService.getStudentsByGroup(groupId);

            Map<String, String> groupScores = allParams.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith("group_subRubric_") ||
                                entry.getKey().startsWith("group_rubric_"))
                .filter(entry -> !entry.getKey().contains("_comment_"))
                .collect(Collectors.toMap(
                    e -> e.getKey().substring(6),
                    Map.Entry::getValue));

            Map<Integer, String> groupComments = new HashMap<>();
            for (Map.Entry<String, String> entry : allParams.entrySet()) {
                if (entry.getKey().startsWith("group_comment_")) {
                    try {
                        int index = Integer.parseInt(entry.getKey().substring(14));
                        groupComments.put(index, entry.getValue());
                    } catch (NumberFormatException e) {
                    }
                }
            }

            Map<Long, Map<Integer, String>> groupRubricComments = new HashMap<>();
            for (Map.Entry<String, String> entry : allParams.entrySet()) {
                if (entry.getKey().startsWith("group_rubric_") && entry.getKey().contains("_comment_")) {
                    try {
                        String key = entry.getKey().substring(13);
                        String[] parts = key.split("_comment_");
                        if (parts.length == 2) {
                            Long rubricId = Long.parseLong(parts[0]);
                            Integer commentIndex = Integer.parseInt(parts[1]);

                            groupRubricComments.computeIfAbsent(rubricId, k -> new HashMap<>())
                                .put(commentIndex, entry.getValue());
                        }
                    } catch (NumberFormatException e) {
                    }
                }
            }

            if (!groupScores.isEmpty() || !groupComments.isEmpty() || !groupRubricComments.isEmpty()) {
                lecturerAssessmentService.saveEvaluationScores(
                    assessmentId,
                    lecturer.getId(),
                    lecturer.getEmail(),
                    groupId,
                    true,
                    "Group Assessment",
                    groupScores,
                    groupComments,
                    groupRubricComments,
                    "save".equalsIgnoreCase(action)
                );
            }

            for (Student student : groupStudents) {
                String studentPrefix = "student_" + student.getId() + "_";

                Map<String, String> studentScores = allParams.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith(studentPrefix + "subRubric_") ||
                                    entry.getKey().startsWith(studentPrefix + "rubric_"))
                    .filter(entry -> !entry.getKey().contains("_comment_"))
                    .collect(Collectors.toMap(
                        e -> e.getKey().substring(studentPrefix.length()),
                        Map.Entry::getValue));

                Map<Integer, String> studentComments = new HashMap<>();
                for (Map.Entry<String, String> entry : allParams.entrySet()) {
                    if (entry.getKey().startsWith(studentPrefix + "comment_")) {
                        try {
                            int index = Integer.parseInt(entry.getKey().substring((studentPrefix + "comment_").length()));
                            studentComments.put(index, entry.getValue());
                        } catch (NumberFormatException e) {
                        }
                    }
                }

                Map<Long, Map<Integer, String>> studentRubricComments = new HashMap<>();
                for (Map.Entry<String, String> entry : allParams.entrySet()) {
                    if (entry.getKey().startsWith(studentPrefix + "rubric_") &&
                        entry.getKey().contains("_comment_")) {
                        try {
                            String key = entry.getKey().substring(studentPrefix.length() + 7);
                            String[] parts = key.split("_comment_");
                            if (parts.length == 2) {
                                Long rubricId = Long.parseLong(parts[0]);
                                Integer commentIndex = Integer.parseInt(parts[1]);

                                studentRubricComments.computeIfAbsent(rubricId, k -> new HashMap<>())
                                    .put(commentIndex, entry.getValue());
                            }
                        } catch (NumberFormatException e) {
                        }
                    }
                }

                if (!studentScores.isEmpty() || !studentComments.isEmpty() || !studentRubricComments.isEmpty()) {
                    lecturerAssessmentService.saveEvaluationScores(
                        assessmentId,
                        lecturer.getId(),
                        lecturer.getEmail(),
                        student.getId(),
                        false,
                        "Individual Assessment",
                        studentScores,
                        studentComments,
                        studentRubricComments,
                        "save".equalsIgnoreCase(action)
                    );
                }
            }

            if ("save".equalsIgnoreCase(action)) {
                redirectAttributes.addFlashAttribute("successMessage",
                    "✓ Progress saved. You can continue this evaluation later.");
                if (progressStreamService != null) {
                    try {
                        progressStreamService.broadcastProgress(assessmentId);
                    } catch (Exception ex) {
                        logger.debug("Failed to broadcast SSE progress for assessment {}", assessmentId, ex);
                    }
                }
                return "redirect:/lecturer/assessments/" + assessmentId
                    + "/evaluate?groupId=" + groupId;
            }

            boolean isComplete = lecturerAssessmentService.isGroupEvaluationComplete(
                assessment, lecturer, groupId);

            if ("submit".equalsIgnoreCase(action) && !isComplete) {
                redirectAttributes.addFlashAttribute("errorMessage",
                    "Please complete all required marks and comments before submitting.");
                return "redirect:/lecturer/assessments/" + assessmentId
                    + "/evaluate?groupId=" + groupId;
            }

            if (isComplete) {
                redirectAttributes.addFlashAttribute("successMessage",
                    "✓ Evaluation completed successfully for all students in the group!");
            } else {
                redirectAttributes.addFlashAttribute("successMessage",
                    "✓ Progress saved! Your evaluation is incomplete. Please complete all rubrics and comments to finish.");
            }

            if (progressStreamService != null) {
                try {
                    progressStreamService.broadcastProgress(assessmentId);
                } catch (Exception ex) {
                    logger.debug("Failed to broadcast SSE progress for assessment {}: {}", assessmentId, ex.getMessage());
                }
            }
            
        } catch (Exception e) {
            logger.error("Error submitting combined evaluation for Assessment ID {}: {}", assessmentId, e.getMessage(), e);
            redirectAttributes.addFlashAttribute("errorMessage", 
                "Error saving evaluation: " + e.getMessage());
            
            String redirectUrl = studentId != null
                ? "redirect:/lecturer/assessments/" + assessmentId + "/evaluate?studentId=" + studentId
                : "redirect:/lecturer/assessments/" + assessmentId + "/evaluate?groupId=" + groupId;
            return redirectUrl;
        }

        return studentId != null
            ? "redirect:/lecturer/assessments/" + assessmentId + "/select-student"
            : "redirect:/lecturer/assessments/" + assessmentId + "/select-group";
    }

    @GetMapping("/{assessmentId}/reports")
    public String showAssessmentReports(
            @PathVariable("assessmentId") Long assessmentId,
            Model model,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        Lecturer lecturer = getCurrentLecturer(authentication);
        Assessment assessment = rubricService.findAssessmentById(assessmentId);
        if (!lecturerCanAccessAssessment(lecturer, assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                "You are not authorized to view reports for this assessment.");
            return "redirect:/lecturer/assessments";
        }

        Assessment effectiveAssessment = assessment.getEffectiveSubmissionAssessment();
        boolean isShared = assessment.isSubmissionShared();

        List<Group> assignedGroups = assignmentRepository.findGroupsByLecturerAndAssessment(lecturer, assessment);
        boolean hasRubricAssignment = rubricAssignmentRepository.existsByLecturerAndAssessment(lecturer, assessment);
        if (hasRubricAssignment && assessment.getCourse() != null) {
            List<Group> allGroupsWithStudents = groupRepository.findAllWithStudentsByCourseId(assessment.getCourse().getId());
            Set<Group> combinedGroups = new HashSet<>(assignedGroups);
            combinedGroups.addAll(allGroupsWithStudents);
            assignedGroups = new ArrayList<>(combinedGroups);
        }

        List<Student> assignedStudents = new ArrayList<>(studentAssignmentRepository.findStudentsByLecturerAndAssessment(lecturer, assessment));
        assignedStudents.sort((s1, s2) -> {
            String name1 = (s1.getUsername() != null && !s1.getUsername().trim().isEmpty()) ? s1.getUsername().trim() : (s1.getEmail() != null ? s1.getEmail() : "");
            String name2 = (s2.getUsername() != null && !s2.getUsername().trim().isEmpty()) ? s2.getUsername().trim() : (s2.getEmail() != null ? s2.getEmail() : "");
            return name1.compareToIgnoreCase(name2);
        });

        Map<Long, AssessmentSubmission> groupSubmissions = assessmentSubmissionService.getGroupSubmissionsMap(assessment);
        Map<Long, AssessmentSubmission> studentSubmissions = assessmentSubmissionService.getStudentSubmissionsMap(assessment);

        model.addAttribute("assessment", assessment);
        model.addAttribute("effectiveAssessment", effectiveAssessment);
        model.addAttribute("isShared", isShared);
        model.addAttribute("assignedGroups", assignedGroups);
        model.addAttribute("assignedStudents", assignedStudents);
        model.addAttribute("groupSubmissions", groupSubmissions);
        model.addAttribute("studentSubmissions", studentSubmissions);
        model.addAttribute("studentGroupMap", adminService != null ? adminService.getStudentGroupMapForActiveCourse(assignedStudents) : Collections.emptyMap());

        return "lecturer_assessment_reports";
    }

    @GetMapping("/{assessmentId}/reports/view")
    public String viewReportForTarget(
            @PathVariable("assessmentId") Long assessmentId,
            @RequestParam(value = "groupId", required = false) Long groupId,
            @RequestParam(value = "studentId", required = false) Long studentId,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        Lecturer lecturer = getCurrentLecturer(authentication);
        Assessment assessment = rubricService.findAssessmentById(assessmentId);
        if (!lecturerCanAccessAssessment(lecturer, assessment)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Not authorized.");
            return "redirect:/lecturer/assessments";
        }

        Group group = groupId != null ? groupRepository.findById(groupId).orElse(null) : null;
        Student student = studentId != null ? studentRepository.findById(studentId).orElse(null) : null;
        Optional<AssessmentSubmission> subOpt = assessmentSubmissionService.getSubmissionForTarget(assessment, group, student);
        if (subOpt.isPresent()) {
            return "redirect:/lecturer/assessments/submissions/" + subOpt.get().getId() + "/file";
        }
        redirectAttributes.addFlashAttribute("errorMessage", "No report submission found for this target.");
        return "redirect:/lecturer/assessments/" + assessmentId + "/reports";
    }

    @GetMapping("/submissions/{submissionId}/file")
    public ResponseEntity<Resource> streamSubmissionFile(
            @PathVariable("submissionId") Long submissionId,
            Authentication authentication) {

        Lecturer lecturer = getCurrentLecturer(authentication);
        var submissionOpt = assessmentSubmissionService.getSubmissionById(submissionId);
        if (submissionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var submission = submissionOpt.get();
        if (!lecturerCanAccessAssessment(lecturer, submission.getAssessment())) {
            return ResponseEntity.status(403).build();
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

    @GetMapping("/submissions/{submissionId}/annotations")
    @ResponseBody
    @Transactional(readOnly = true)
    public ResponseEntity<List<SubmissionAnnotation>> getSubmissionAnnotations(
            @PathVariable("submissionId") Long submissionId,
            Authentication authentication) {

        Lecturer lecturer = getCurrentLecturer(authentication);
        var submissionOpt = assessmentSubmissionService.getSubmissionById(submissionId);
        if (submissionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (!lecturerCanAccessAssessment(lecturer, submissionOpt.get().getAssessment())) {
            return ResponseEntity.status(403).build();
        }

        List<SubmissionAnnotation> annotations =
                assessmentSubmissionService.getAnnotationsForSubmission(submissionOpt.get());

        return ResponseEntity.ok(annotations);
    }

    @PostMapping("/submissions/{submissionId}/annotations")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> saveSubmissionAnnotation(
            @PathVariable("submissionId") Long submissionId,
            @RequestBody Map<String, Object> payload,
            Authentication authentication) {

        Lecturer lecturer = getCurrentLecturer(authentication);
        var submissionOpt = assessmentSubmissionService.getSubmissionById(submissionId);
        if (submissionOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (!lecturerCanAccessAssessment(lecturer, submissionOpt.get().getAssessment())) {
            return ResponseEntity.status(403).build();
        }

        Integer pageNumber = payload.get("pageNumber") != null ? Integer.valueOf(payload.get("pageNumber").toString()) : 1;
        String strokesJson = payload.get("strokesJson") != null ? payload.get("strokesJson").toString() : "[]";

        SubmissionAnnotation annotation = assessmentSubmissionService.saveOrUpdateAnnotation(
                submissionOpt.get(),
                lecturer,
                pageNumber,
                strokesJson
        );

        Map<String, Object> response = new HashMap<>();
        response.put("status", "success");
        response.put("annotationId", annotation != null ? annotation.getId() : null);
        response.put("pageNumber", annotation != null ? annotation.getPageNumber() : pageNumber);

        return ResponseEntity.ok(response);
    }
}