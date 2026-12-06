package model;

import java.util.ArrayList;
import java.util.List;

/**
 * The documentation of one project, as the AI module sees it.
 *
 * <p>IMTIDAD stores a project's fields across several classes
 * ({@link StoredProject}, {@link CourseProject}, {@link GraduationProject}),
 * and the 7-step wizard collects fields (summary, solution, passport
 * answers) that have no single model class yet. This class gathers
 * everything the AI services need into one object, so the AI code never
 * has to know which subclass a project is. Fields that are unknown are
 * left {@code null} (or {@code -1} for the completion percentage) and the
 * AI services treat "unknown" as "missing", never as a fact.</p>
 */
public final class ProjectDocumentation {

    private final Project project;
    private final String summary;
    private final String solutionDescription;
    private final List<String> technologies;
    private final List<String> teamMembers;
    private final String repositoryUrl;
    private final String demoUrl;
    private final String documentationUrl;
    /** 0-100, or -1 when the completion percentage is unknown. */
    private final int completionPercentage;
    private final String whatWorks;
    private final String incompleteParts;
    /** Expected values: PUBLIC, ON_REQUEST, UNAVAILABLE (or null when unknown). */
    private final String sourceCodeAvailability;
    /** Null means "the student has not said whether it is open for continuation". */
    private final Boolean openForContinuation;
    private final String suggestedImprovements;
    private final String courseName;

    public ProjectDocumentation(Project project, String summary, String solutionDescription,
                                List<String> technologies, List<String> teamMembers,
                                String repositoryUrl, String demoUrl, String documentationUrl,
                                int completionPercentage, String whatWorks, String incompleteParts,
                                String sourceCodeAvailability, Boolean openForContinuation,
                                String suggestedImprovements, String courseName) {
        this.project = project;
        this.summary = summary;
        this.solutionDescription = solutionDescription;
        this.technologies = technologies == null ? List.of() : List.copyOf(technologies);
        this.teamMembers = teamMembers == null ? List.of() : List.copyOf(teamMembers);
        this.repositoryUrl = repositoryUrl;
        this.demoUrl = demoUrl;
        this.documentationUrl = documentationUrl;
        this.completionPercentage = completionPercentage;
        this.whatWorks = whatWorks;
        this.incompleteParts = incompleteParts;
        this.sourceCodeAvailability = sourceCodeAvailability;
        this.openForContinuation = openForContinuation;
        this.suggestedImprovements = suggestedImprovements;
        this.courseName = courseName;
    }

    /** Minimal documentation built from a stored project only. */
    public ProjectDocumentation(Project project) {
        this(project, null, null, List.of(), List.of(), null, null, null,
                -1, null, null, null, null, null, null);
    }

    /**
     * Builds documentation from whatever the project object already
     * carries. StoredProject contributes its tech-stack string, repository
     * link, team members and course; CourseProject / GraduationProject
     * contribute their tech-stack list, repository link and completion
     * percentage. Summary, solution and passport answers are not stored
     * on these classes yet, so they stay null here and the caller (the
     * wizard) should fill them in when it has them.
     */
    public static ProjectDocumentation fromProject(Project project) {
        if (project == null) {
            return new ProjectDocumentation(null);
        }
        List<String> technologies = List.of();
        List<String> teamMembers = List.of();
        String repositoryUrl = null;
        String courseName = null;
        int completionPercentage = -1;

        if (project instanceof StoredProject stored) {
            technologies = splitList(stored.getTechStack());
            teamMembers = splitList(stored.getTeamMembers());
            repositoryUrl = stored.getRepositoryUrl();
            courseName = stored.getCourseName();
        } else if (project instanceof CourseProject course) {
            technologies = course.getTechStack() == null ? List.of() : course.getTechStack();
            repositoryUrl = course.getRepositoryUrl();
            courseName = course.getCourseName();
            completionPercentage = course.getCompletionPercentage();
        } else if (project instanceof GraduationProject graduation) {
            technologies = graduation.getTechStack() == null ? List.of() : graduation.getTechStack();
            repositoryUrl = graduation.getRepositoryUrl();
            completionPercentage = graduation.getCompletionPercentage();
        }
        return new ProjectDocumentation(project, null, null, technologies, teamMembers,
                repositoryUrl, null, null, completionPercentage,
                null, null, null, null, null, courseName);
    }

    private static List<String> splitList(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> items = new ArrayList<>();
        for (String part : text.split("[,;،\\n]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                items.add(trimmed);
            }
        }
        return items;
    }

    /** All searchable text of this project: title, summary, problem, solution, technologies, course. */
    public String documentText() {
        StringBuilder text = new StringBuilder();
        if (project != null) {
            appendText(text, project.getTitle());
            appendText(text, project.getProblemStatement());
        }
        appendText(text, summary);
        appendText(text, solutionDescription);
        appendText(text, String.join(" ", technologies));
        appendText(text, courseName);
        return text.toString();
    }

    private static void appendText(StringBuilder target, String value) {
        if (value != null && !value.isBlank()) {
            if (target.length() > 0) {
                target.append(' ');
            }
            target.append(value.trim());
        }
    }

    public Project getProject() { return project; }
    public String getSummary() { return summary; }
    public String getSolutionDescription() { return solutionDescription; }
    public List<String> getTechnologies() { return technologies; }
    public List<String> getTeamMembers() { return teamMembers; }
    public String getRepositoryUrl() { return repositoryUrl; }
    public String getDemoUrl() { return demoUrl; }
    public String getDocumentationUrl() { return documentationUrl; }
    public int getCompletionPercentage() { return completionPercentage; }
    public String getWhatWorks() { return whatWorks; }
    public String getIncompleteParts() { return incompleteParts; }
    public String getSourceCodeAvailability() { return sourceCodeAvailability; }
    public Boolean getOpenForContinuation() { return openForContinuation; }
    public String getSuggestedImprovements() { return suggestedImprovements; }
    public String getCourseName() { return courseName; }
}
