package com.capstone.adproject.model;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Transient;
import jakarta.persistence.Table;
import jakarta.persistence.Index;

import org.hibernate.annotations.Filter;

@Filter(name = "courseScopeFilter", condition = "{alias}.course_id = :activeCourseId")
@Entity
@Table(name = "assessment", indexes = {
    @Index(name = "idx_assessment_course", columnList = "course_id")
})

public class Assessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    @Column(name = "extra_notes", columnDefinition = "TEXT")
    private String extraNotes;

    @Column(name = "extra_notes_for_student", columnDefinition = "TEXT")
    private String extraNotesForStudent;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne
    @JoinColumn(name = "course_id")
    private Course course;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @OneToMany(mappedBy = "assessment", cascade = CascadeType.ALL, orphanRemoval = true)
    @Filter(name = "courseScopeFilter", condition = "1=1")
    private List<Rubric> rubrics = new ArrayList<>();
    
    @Column(name = "individual_order")
    private Integer individualOrder = 0;
    
    @Column(name = "group_order")
    private Integer groupOrder = 1;

    @Column(name = "group_comment_count")
    private Integer groupCommentCount = 0;
 
    @Column(name = "group_comment_min_length")
    private Integer groupCommentMinLength = 20;

    @Column(name = "group_comments_anonymous")
    private Boolean groupCommentsAnonymous = true;
   
    @ElementCollection
    @Column(name = "label", length = 500)
    @Filter(name = "courseScopeFilter", condition = "1=1")
    private List<String> groupCommentLabels = new ArrayList<>();
    
    @Column(name = "group_comment_min_lengths", columnDefinition = "TEXT")
    private String groupCommentMinLengthsJson;
   
    @Column(name = "group_comment_anonymous_flags", columnDefinition = "TEXT")
    private String groupCommentAnonymousFlagsJson;
  
    @Column(name = "individual_comment_count")
    private Integer individualCommentCount = 0;
    
    @Column(name = "individual_comment_min_length")
    private Integer individualCommentMinLength = 20;
   
    @Column(name = "individual_comments_anonymous")
    private Boolean individualCommentsAnonymous = true;
    
    @ElementCollection
    @Column(name = "label", length = 500)
    @Filter(name = "courseScopeFilter", condition = "1=1")
    private List<String> individualCommentLabels = new ArrayList<>();
    
    @Column(name = "individual_comment_min_lengths", columnDefinition = "TEXT")
    private String individualCommentMinLengthsJson;
    
    @Column(name = "individual_comment_anonymous_flags", columnDefinition = "TEXT")
    private String individualCommentAnonymousFlagsJson;

    @Column(name = "requires_submission")
    private Boolean requiresSubmission = false;

    @Column(name = "submission_title")
    private String submissionTitle;

    @Column(name = "submission_scope", length = 20)
    private String submissionScope = "GROUP";

    @Column(name = "submission_instructions", columnDefinition = "TEXT")
    private String submissionInstructions;

    @Column(name = "max_file_size_mb")
    private Integer maxFileSizeMb = 50;

    @Column(name = "submission_open_at")
    private java.time.LocalDateTime submissionOpenAt;

    @Column(name = "submission_deadline")
    private java.time.LocalDateTime submissionDeadline;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "submission_source_assessment_id")
    private Assessment submissionSourceAssessment;
    
    @Transient
    private static final ObjectMapper objectMapper = new ObjectMapper();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getExtraNotes() { return extraNotes; }
    public void setExtraNotes(String extraNotes) { this.extraNotes = extraNotes; }

    @Transient
    public String getExtraNotesLinkified() {
        return com.capstone.adproject.util.HtmlSanitizerUtil.linkify(this.extraNotes);
    }

    public String getExtraNotesForStudent() { return extraNotesForStudent; }
    public void setExtraNotesForStudent(String extraNotesForStudent) { this.extraNotesForStudent = extraNotesForStudent; }

    @Transient
    public String getExtraNotesForStudentLinkified() {
        return com.capstone.adproject.util.HtmlSanitizerUtil.linkify(this.extraNotesForStudent);
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public List<Rubric> getRubrics() { 
        if (rubrics == null) { 
            rubrics = new ArrayList<>(); 
        }
        return rubrics; 
    }
    
    public void setRubrics(List<Rubric> rubrics) { 
        this.rubrics = rubrics; 
    }
    
    public Integer getIndividualOrder() { return individualOrder; }
    public void setIndividualOrder(Integer individualOrder) { this.individualOrder = individualOrder; }
    
    public Integer getGroupOrder() { return groupOrder; }
    public void setGroupOrder(Integer groupOrder) { this.groupOrder = groupOrder; }
    
    public Integer getGroupCommentCount() {
        return groupCommentCount != null ? groupCommentCount : 0;
    }
    
    public void setGroupCommentCount(Integer groupCommentCount) {
        this.groupCommentCount = groupCommentCount;
    }
    
    public List<String> getGroupCommentLabels() {
        if (groupCommentLabels == null) {
            groupCommentLabels = new ArrayList<>();
        }
        return groupCommentLabels;
    }
    
    public void setGroupCommentLabels(List<String> groupCommentLabels) {
        if (this.groupCommentLabels == null) {
            this.groupCommentLabels = new ArrayList<>();
        } else {
            this.groupCommentLabels.clear();
        }
        if (groupCommentLabels != null) {
            this.groupCommentLabels.addAll(groupCommentLabels);
        }
    }
    
    public String getGroupCommentLabel(int index) {
        if (groupCommentLabels == null || groupCommentLabels.isEmpty() || index >= groupCommentLabels.size()) {
            return "Group Comment " + (index + 1);
        }
        return groupCommentLabels.get(index);
    }
   
    public List<Integer> getGroupCommentMinLengths() {
        if (groupCommentMinLengthsJson == null || groupCommentMinLengthsJson.trim().isEmpty()) {
            
            List<Integer> defaults = new ArrayList<>();
            int count = groupCommentLabels != null ? groupCommentLabels.size() : 0;
            for (int i = 0; i < count; i++) {
                defaults.add(20); 
            }
            return defaults;
        }
        try {
            return objectMapper.readValue(groupCommentMinLengthsJson, new TypeReference<List<Integer>>() {});
        } catch (IOException e) {
            e.printStackTrace();
            return new ArrayList<>();
        }
    }
    
    public void setGroupCommentMinLengths(List<Integer> minLengths) {
        try {
            this.groupCommentMinLengthsJson = objectMapper.writeValueAsString(minLengths);
        } catch (IOException e) {
            e.printStackTrace();
            this.groupCommentMinLengthsJson = "[]";
        }
    }
    
    public Integer getGroupCommentMinLength(int index) {
        List<Integer> minLengths = getGroupCommentMinLengths();
        if (index >= 0 && index < minLengths.size()) {
            return minLengths.get(index);
        }
        return 20;
    }
    
    public List<Boolean> getGroupCommentAnonymousFlags() {
        if (groupCommentAnonymousFlagsJson == null || groupCommentAnonymousFlagsJson.trim().isEmpty()) {
            
            List<Boolean> defaults = new ArrayList<>();
            int count = groupCommentLabels != null ? groupCommentLabels.size() : 0;
            for (int i = 0; i < count; i++) {
                defaults.add(true);
            }
            return defaults;
        }
        try {
            return objectMapper.readValue(groupCommentAnonymousFlagsJson, new TypeReference<List<Boolean>>() {});
        } catch (IOException e) {
            e.printStackTrace();
            return new ArrayList<>();
        }
    }
    
    public void setGroupCommentAnonymousFlags(List<Boolean> anonymousFlags) {
        try {
            this.groupCommentAnonymousFlagsJson = objectMapper.writeValueAsString(anonymousFlags);
        } catch (IOException e) {
            e.printStackTrace();
            this.groupCommentAnonymousFlagsJson = "[]";
        }
    }
    
    public Boolean isGroupCommentAnonymous(int index) {
        List<Boolean> flags = getGroupCommentAnonymousFlags();
        if (index >= 0 && index < flags.size()) {
            return flags.get(index);
        }
        return true; 
    }
    
    @Deprecated
    public Integer getGroupCommentMinLength() {
        return getGroupCommentMinLength(0);
    }
    
    @Deprecated
    public void setGroupCommentMinLength(Integer groupCommentMinLength) {
        this.groupCommentMinLength = groupCommentMinLength;
    }
   
    @Deprecated
    public Boolean getGroupCommentsAnonymous() {
        return isGroupCommentAnonymous(0);
    }
    
    @Deprecated
    public void setGroupCommentsAnonymous(Boolean groupCommentsAnonymous) {
        this.groupCommentsAnonymous = groupCommentsAnonymous;
    }
    
    public Integer getIndividualCommentCount() {
        return individualCommentCount != null ? individualCommentCount : 0;
    }
    
    public void setIndividualCommentCount(Integer individualCommentCount) {
        this.individualCommentCount = individualCommentCount;
    }
    
    public List<String> getIndividualCommentLabels() {
        if (individualCommentLabels == null) {
            individualCommentLabels = new ArrayList<>();
        }
        return individualCommentLabels;
    }
    
    public void setIndividualCommentLabels(List<String> individualCommentLabels) {
        if (this.individualCommentLabels == null) {
            this.individualCommentLabels = new ArrayList<>();
        } else {
            this.individualCommentLabels.clear();
        }
        if (individualCommentLabels != null) {
            this.individualCommentLabels.addAll(individualCommentLabels);
        }
    }
    
    public String getIndividualCommentLabel(int index) {
        if (index < 0) {
            return "Individual Comment 1";
        }
        if (individualCommentLabels == null || individualCommentLabels.isEmpty() || index >= individualCommentLabels.size()) {
            return "Individual Comment " + (index + 1);
        }
        return individualCommentLabels.get(index);
    }
    
    public List<Integer> getIndividualCommentMinLengths() {
        if (individualCommentMinLengthsJson == null || individualCommentMinLengthsJson.trim().isEmpty()) {
           
            List<Integer> defaults = new ArrayList<>();
            int count = individualCommentLabels != null ? individualCommentLabels.size() : 0;
            for (int i = 0; i < count; i++) {
                defaults.add(20); 
            }
            return defaults;
        }
        try {
            return objectMapper.readValue(individualCommentMinLengthsJson, new TypeReference<List<Integer>>() {});
        } catch (IOException e) {
            e.printStackTrace();
            return new ArrayList<>();
        }
    }
    
    public void setIndividualCommentMinLengths(List<Integer> minLengths) {
        try {
            this.individualCommentMinLengthsJson = objectMapper.writeValueAsString(minLengths);
        } catch (IOException e) {
            e.printStackTrace();
            this.individualCommentMinLengthsJson = "[]";
        }
    }
    
    public Integer getIndividualCommentMinLength(int index) {
        List<Integer> minLengths = getIndividualCommentMinLengths();
        if (index >= 0 && index < minLengths.size()) {
            return minLengths.get(index);
        }
        return 20; 
    }
    
    public List<Boolean> getIndividualCommentAnonymousFlags() {
        if (individualCommentAnonymousFlagsJson == null || individualCommentAnonymousFlagsJson.trim().isEmpty()) {
           
            List<Boolean> defaults = new ArrayList<>();
            int count = individualCommentLabels != null ? individualCommentLabels.size() : 0;
            for (int i = 0; i < count; i++) {
                defaults.add(true); 
            }
            return defaults;
        }
        try {
            return objectMapper.readValue(individualCommentAnonymousFlagsJson, new TypeReference<List<Boolean>>() {});
        } catch (IOException e) {
            e.printStackTrace();
            return new ArrayList<>();
        }
    }
    
    public void setIndividualCommentAnonymousFlags(List<Boolean> anonymousFlags) {
        try {
            this.individualCommentAnonymousFlagsJson = objectMapper.writeValueAsString(anonymousFlags);
        } catch (IOException e) {
            e.printStackTrace();
            this.individualCommentAnonymousFlagsJson = "[]";
        }
    }
    
    public Boolean isIndividualCommentAnonymous(int index) {
        List<Boolean> flags = getIndividualCommentAnonymousFlags();
        if (index >= 0 && index < flags.size()) {
            return flags.get(index);
        }
        return true; 
    }
    
    @Deprecated
    public Integer getIndividualCommentMinLength() {
        return getIndividualCommentMinLength(0);
    }
    
    @Deprecated
    public void setIndividualCommentMinLength(Integer individualCommentMinLength) {
        this.individualCommentMinLength = individualCommentMinLength;
    }

    @Deprecated
    public Boolean getIndividualCommentsAnonymous() {
        return isIndividualCommentAnonymous(0);
    }
    
    @Deprecated
    public void setIndividualCommentsAnonymous(Boolean individualCommentsAnonymous) {
        this.individualCommentsAnonymous = individualCommentsAnonymous;
    }
    
    public Integer getCommentCountForType(String assessmentType) {
        if (assessmentType != null && assessmentType.toLowerCase().contains("group")) {
            return getGroupCommentCount();
        } else {
            return getIndividualCommentCount();
        }
    }
    
    public Integer getCommentMinLengthForType(String assessmentType, int index) {
        if (assessmentType != null && assessmentType.toLowerCase().contains("group")) {
            return getGroupCommentMinLength(index);
        } else {
            return getIndividualCommentMinLength(index);
        }
    }
    
    @Deprecated
    public Integer getCommentMinLengthForType(String assessmentType) {
        return getCommentMinLengthForType(assessmentType, 0);
    }
    
    public Boolean getCommentsAnonymousForType(String assessmentType, int index) {
        if (assessmentType != null && assessmentType.toLowerCase().contains("group")) {
            return isGroupCommentAnonymous(index);
        } else {
            return isIndividualCommentAnonymous(index);
        }
    }
    
    @Deprecated
    public Boolean getCommentsAnonymousForType(String assessmentType) {
        return getCommentsAnonymousForType(assessmentType, 0);
    }
    
    public String getCommentLabelForType(String assessmentType, int index) {
        if (assessmentType != null && assessmentType.toLowerCase().contains("group")) {
            return getGroupCommentLabel(index);
        } else {
            return getIndividualCommentLabel(index);
        }
    }

    @Transient
    private double totalMarks;

    public double getTotalMarks() {
        double rubricMarks = this.getRubrics().stream()
                .mapToDouble(rubric -> rubric.getMarks() != null ? rubric.getMarks().doubleValue() : 0.0)
                .sum();

        this.totalMarks = rubricMarks; 
        return this.totalMarks;
    }

    public void setTotalMarks(double totalMarks) {
        this.totalMarks = totalMarks;
    }

    @Transient
    private Map<Integer, Double> cloMarks;

    public Map<Integer, Double> getCloMarks() {
        return this.getRubrics().stream()
            .filter(r -> r.getClo() != null && r.getCloMarks() != null)
            .collect(Collectors.groupingBy(
                Rubric::getClo,
                Collectors.summingDouble(Rubric::getCloMarks)
            ));
    }

    public void setCloMarks(Map<Integer, Double> cloMarks) {
        this.cloMarks = cloMarks;
    }
    
    public void addRubric(Rubric rubric) {
        if (this.rubrics == null) {
            this.rubrics = new ArrayList<>();
        }
        this.rubrics.add(rubric);
        rubric.setAssessment(this);
    }
    
    public void removeRubric(Rubric rubric) {
        if (this.rubrics != null) {
            this.rubrics.remove(rubric);
        }
        rubric.setAssessment(null);
    }

    public Boolean getRequiresSubmission() {
        return requiresSubmission != null ? requiresSubmission : false;
    }

    public void setRequiresSubmission(Boolean requiresSubmission) {
        this.requiresSubmission = requiresSubmission;
    }

    public String getSubmissionScope() {
        return submissionScope != null ? submissionScope : "GROUP";
    }

    public void setSubmissionScope(String submissionScope) {
        this.submissionScope = submissionScope;
    }

    public String getSubmissionInstructions() {
        return submissionInstructions;
    }

    public String getSubmissionInstructionsLinkified() {
        return com.capstone.adproject.util.HtmlSanitizerUtil.linkify(submissionInstructions);
    }

    public void setSubmissionInstructions(String submissionInstructions) {
        this.submissionInstructions = submissionInstructions;
    }

    public String getSubmissionTitle() {
        return submissionTitle;
    }

    public void setSubmissionTitle(String submissionTitle) {
        this.submissionTitle = submissionTitle;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public Assessment getSubmissionSourceAssessment() {
        return submissionSourceAssessment;
    }

    public void setSubmissionSourceAssessment(Assessment submissionSourceAssessment) {
        this.submissionSourceAssessment = submissionSourceAssessment;
    }

    public boolean isSubmissionShared() {
        return Boolean.TRUE.equals(this.getRequiresSubmission()) && this.submissionSourceAssessment != null;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public Assessment getEffectiveSubmissionAssessment() {
        return this.submissionSourceAssessment != null ? this.submissionSourceAssessment : this;
    }

    public String getEffectiveSubmissionTitle() {
        if (submissionTitle != null && !submissionTitle.trim().isEmpty()) {
            return submissionTitle.trim();
        }
        if (submissionSourceAssessment != null && submissionSourceAssessment.getSubmissionTitle() != null
                && !submissionSourceAssessment.getSubmissionTitle().trim().isEmpty()) {
            return submissionSourceAssessment.getSubmissionTitle().trim();
        }
        return "Report / Assignment Submission";
    }

    public String getEffectiveSubmissionScope() {
        if (submissionSourceAssessment != null && submissionSourceAssessment.getSubmissionScope() != null) {
            return submissionSourceAssessment.getSubmissionScope();
        }
        return getSubmissionScope();
    }

    public String getEffectiveSubmissionInstructions() {
        if (submissionInstructions != null && !submissionInstructions.trim().isEmpty()) {
            return submissionInstructions.trim();
        }
        if (submissionSourceAssessment != null && submissionSourceAssessment.getSubmissionInstructions() != null) {
            return submissionSourceAssessment.getSubmissionInstructions().trim();
        }
        return "";
    }

    public Integer getMaxFileSizeMb() {
        return maxFileSizeMb != null ? Math.min(maxFileSizeMb, 50) : 50;
    }

    public void setMaxFileSizeMb(Integer maxFileSizeMb) {
        if (maxFileSizeMb != null && maxFileSizeMb > 50) {
            this.maxFileSizeMb = 50;
        } else if (maxFileSizeMb != null && maxFileSizeMb < 1) {
            this.maxFileSizeMb = 1;
        } else {
            this.maxFileSizeMb = maxFileSizeMb != null ? maxFileSizeMb : 50;
        }
    }

    public java.time.LocalDateTime getSubmissionOpenAt() {
        return submissionOpenAt;
    }

    public void setSubmissionOpenAt(java.time.LocalDateTime submissionOpenAt) {
        this.submissionOpenAt = submissionOpenAt;
    }

    public java.time.LocalDateTime getSubmissionDeadline() {
        return submissionDeadline;
    }

    public void setSubmissionDeadline(java.time.LocalDateTime submissionDeadline) {
        this.submissionDeadline = submissionDeadline;
    }

    public java.time.LocalDateTime getEffectiveSubmissionOpenAt() {
        if (submissionOpenAt != null) {
            return submissionOpenAt;
        }
        if (submissionSourceAssessment != null) {
            return submissionSourceAssessment.getSubmissionOpenAt();
        }
        return null;
    }

    public java.time.LocalDateTime getEffectiveSubmissionDeadline() {
        if (submissionDeadline != null) {
            return submissionDeadline;
        }
        if (submissionSourceAssessment != null) {
            return submissionSourceAssessment.getSubmissionDeadline();
        }
        return null;
    }
}