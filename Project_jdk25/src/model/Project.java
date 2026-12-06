package model;

import com.imtidad.exception.ValidationException;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Abstract base class for all academic projects.
 * Enforces encapsulation and status-transition validation.
 */
public abstract class Project {

    private int projectId;
    private String title;
    private String problemStatement;
    private PublicationStatus publicationStatus;

    private IntegerProperty projectIdProperty;
    private StringProperty titleProperty;
    private StringProperty problemStatementProperty;

    public Project(int projectId, String title, String problemStatement, PublicationStatus publicationStatus) {
        setProjectId(projectId);
        setTitle(title);
        setProblemStatement(problemStatement);
        setPublicationStatus(publicationStatus);
    }

    // --- Encapsulation: Validated Getters and Setters ---

    public int getProjectId() {
        return projectId;
    }

    public void setProjectId(int projectId) {
        if (projectId <= 0) {
            throw new ValidationException("رقم المشروع يجب أن يكون موجباً.");
        }
        this.projectId = projectId;
        if (projectIdProperty != null) {
            projectIdProperty.set(projectId);
        }
    }

    public IntegerProperty projectIdProperty() {
        if (projectIdProperty == null) {
            projectIdProperty = new SimpleIntegerProperty(this, "projectId", projectId);
        }
        return projectIdProperty;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        if (title == null || title.trim().isEmpty()) {
            throw new ValidationException("عنوان المشروع لا يمكن أن يكون فارغاً.");
        }
        this.title = title;
        if (titleProperty != null) {
            titleProperty.set(title);
        }
    }

    public StringProperty titleProperty() {
        if (titleProperty == null) {
            titleProperty = new SimpleStringProperty(this, "title", title);
        }
        return titleProperty;
    }

    public String getProblemStatement() {
        return problemStatement;
    }

    public void setProblemStatement(String problemStatement) {
        this.problemStatement = problemStatement;
        if (problemStatementProperty != null) {
            problemStatementProperty.set(problemStatement);
        }
    }

    public StringProperty problemStatementProperty() {
        if (problemStatementProperty == null) {
            problemStatementProperty = new SimpleStringProperty(this, "problemStatement", problemStatement);
        }
        return problemStatementProperty;
    }

    public PublicationStatus getPublicationStatus() {
        return publicationStatus;
    }

    public void setPublicationStatus(PublicationStatus publicationStatus) {
        if (publicationStatus == null) {
            throw new ValidationException("حالة النشر لا يمكن أن تكون فارغة.");
        }
        this.publicationStatus = publicationStatus;
    }

    /**
     * Transitions the publication status while enforcing the lifecycle rules.
     *
     * @param next the target status
     */
    public void transitionStatus(PublicationStatus next) {
        if (this.publicationStatus == null) {
            setPublicationStatus(next);
            return;
        }
        this.publicationStatus.validateTransition(next);
        setPublicationStatus(next);
    }

    // Abstract method to be implemented by subclasses
    public abstract ProjectType getProjectType();

    @Override
    public String toString() {
        return "Project{" +
                "projectId=" + projectId +
                ", title='" + title + '\'' +
                ", publicationStatus=" + publicationStatus +
                ", type=" + getProjectType() +
                '}';
    }
}
