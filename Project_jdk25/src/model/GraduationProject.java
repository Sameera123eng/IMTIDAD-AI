package model;

import com.imtidad.exception.ValidationException;

import java.util.List;

public class GraduationProject extends Project {
    private String advisor;           // المشرف الأكاديمي
    private String graduationTerm;    // فصل التخرج
    private int academicYear;         // العام الأكاديمي
    private String defenseDate;       // تاريخ المناقشة
    private String department;        // القسم الأكاديمي
    private List<String> techStack;   // التقنيات المستخدمة
    private String repositoryUrl;     // رابط المستودع
    private int completionPercentage; // نسبة الاكتمال

    // 1. الـ Constructor الشامل الجديد
    public GraduationProject(int projectId, String title, String problemStatement, PublicationStatus publicationStatus,
                             String advisor, String graduationTerm, int academicYear, String defenseDate,
                             String department, List<String> techStack, String repositoryUrl, int completionPercentage) {
        super(projectId, title, problemStatement, publicationStatus);
        setAdvisor(advisor);
        setGraduationTerm(graduationTerm);
        setAcademicYear(academicYear);
        setDefenseDate(defenseDate);
        setDepartment(department);
        setTechStack(techStack);
        setRepositoryUrl(repositoryUrl);
        setCompletionPercentage(completionPercentage);
    }

    // 2. الـ Constructor القديم (المبسط) ليتوافق مع الـ Repository الحالي دون أخطاء
    public GraduationProject(int projectId, String title, String problemStatement, PublicationStatus publicationStatus,
                             String advisor, int academicYear, String defenseDate, String department) {
        super(projectId, title, problemStatement, publicationStatus);
        setAdvisor(advisor);
        setAcademicYear(academicYear);
        setDefenseDate(defenseDate);
        setDepartment(department);
        this.graduationTerm = "Fall";
        this.completionPercentage = 0;
    }

    @Override
    public ProjectType getProjectType() {
        return ProjectType.GRADUATION_PROJECT;
    }

    // --- Getters and Setters ---

    public String getAdvisor() {
        return advisor;
    }

    public void setAdvisor(String advisor) {
        if (advisor == null || advisor.trim().isEmpty()) {
            throw new ValidationException("اسم المشرف لا يمكن أن يكون فارغاً.");
        }
        this.advisor = advisor;
    }

    public String getGraduationTerm() {
        return graduationTerm;
    }

    public void setGraduationTerm(String graduationTerm) {
        this.graduationTerm = graduationTerm;
    }

    public int getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(int academicYear) {
        if (academicYear <= 0) {
            throw new ValidationException("العام الأكاديمي غير صالح.");
        }
        this.academicYear = academicYear;
    }

    public String getDefenseDate() {
        return defenseDate;
    }

    public void setDefenseDate(String defenseDate) {
        this.defenseDate = defenseDate;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public List<String> getTechStack() {
        return techStack;
    }

    public void setTechStack(List<String> techStack) {
        this.techStack = techStack;
    }

    public String getRepositoryUrl() {
        return repositoryUrl;
    }

    public void setRepositoryUrl(String repositoryUrl) {
        this.repositoryUrl = repositoryUrl;
    }

    public int getCompletionPercentage() {
        return completionPercentage;
    }

    public void setCompletionPercentage(int completionPercentage) {
        if (completionPercentage < 0 || completionPercentage > 100) {
            throw new ValidationException("نسبة الاكتمال يجب أن تكون بين 0 و 100.");
        }
        this.completionPercentage = completionPercentage;
    }
}