package com.imtidad.controller;

import com.imtidad.contract.IAiReviewAssistantService;
import com.imtidad.contract.IReviewService;
import com.imtidad.service.AiReviewAssistantService;
import com.imtidad.service.ProjectService;
import com.imtidad.service.ReviewService;
import com.imtidad.util.SessionManager;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.stage.Stage;
import model.Project;
import model.ProjectDocumentation;
import model.PublicationStatus;
import model.ReviewQueueItem;
import model.StoredProject;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reviewer workspace dedicated only to academic project-review decisions. */
public class ReviewQueueController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm");

    private final IReviewService reviewService;
    private final ObservableList<ReviewQueueItem> visibleProjects = FXCollections.observableArrayList();
    private List<ReviewQueueItem> allProjects = new ArrayList<>();
    // AI reviewer assistant (additive, display only). It produces a readiness
    // report; it never approves, rejects or changes a project's status.
    private final AiReviewAssistantService aiReviewAssistant = new AiReviewAssistantService();
    private final ProjectService projectService = new ProjectService();

    @FXML private Label lblReviewerName;
    @FXML private Label lblReviewState;
    @FXML private TextField txtProjectSearch;
    @FXML private ComboBox<String> cmbProjectTypeFilter;
    @FXML private TableView<ReviewQueueItem> tblProjects;
    @FXML private TableColumn<ReviewQueueItem, Number> colProjectId;
    @FXML private TableColumn<ReviewQueueItem, String> colProjectTitle;
    @FXML private TableColumn<ReviewQueueItem, String> colProjectType;
    @FXML private TableColumn<ReviewQueueItem, String> colProjectOwner;
    @FXML private TableColumn<ReviewQueueItem, String> colProjectDate;
    @FXML private Label lblSelectedProjectTitle;
    @FXML private Label lblSelectedProjectMeta;
    @FXML private TextArea txtProjectProblem;
    @FXML private CheckBox chkProblemClarity;
    @FXML private CheckBox chkDatasetsValid;
    @FXML private CheckBox chkOwnershipProof;
    @FXML private CheckBox chkFileIntegrity;
    @FXML private TextArea txtReviewComments;
    @FXML private Button btnApproveProject;
    @FXML private Button btnRequestChanges;
    @FXML private Button btnRejectProject;
    @FXML private Button btnAiReviewAssistant;
    @FXML private Label lblAiReadinessScore;
    @FXML private Label lblAiDuplicateWarning;
    @FXML private TextArea txtAiReviewReport;

    public ReviewQueueController() { this(new ReviewService()); }

    public ReviewQueueController(IReviewService reviewService) {
        if (reviewService == null) throw new IllegalArgumentException("Review service cannot be null.");
        this.reviewService = reviewService;
    }

    @FXML
    public void initialize() {
        if (SessionManager.getCurrentUser() != null) {
            lblReviewerName.setText(SessionManager.getCurrentUser().getUsername() + " · "
                    + SessionManager.getCurrentUser().getRoleName());
        }
        configureTable();
        configureFilters();
        clearProjectDetails();
        refreshAll();
    }

    private void configureTable() {
        colProjectId.setCellValueFactory(data -> new SimpleIntegerProperty(data.getValue().getProjectId()));
        colProjectTitle.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getTitle()));
        colProjectType.setCellValueFactory(data -> new SimpleStringProperty(
                arabicProjectType(data.getValue().getProjectType().name())));
        colProjectOwner.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getOwnerName()));
        colProjectDate.setCellValueFactory(data -> new SimpleStringProperty(formatDate(data.getValue().getSubmittedAt())));
        tblProjects.setItems(visibleProjects);
        tblProjects.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldValue, value) -> showProject(value));
    }

    private void configureFilters() {
        cmbProjectTypeFilter.getItems().setAll("الكل", "مشروع مقرر", "مشروع تخرج");
        cmbProjectTypeFilter.setValue("الكل");
        txtProjectSearch.textProperty().addListener((obs, oldValue, value) -> applyProjectFilter());
        cmbProjectTypeFilter.valueProperty().addListener((obs, oldValue, value) -> applyProjectFilter());
    }

    @FXML
    public void refreshAll() {
        try {
            allProjects = reviewService.getPendingProjectReviews();
            applyProjectFilter();
            lblReviewState.setText("جاهز · " + allProjects.size() + " مشروع بانتظار قرار المراجعة");
        } catch (RuntimeException error) {
            lblReviewState.setText("تعذر تحميل طابور المراجعة");
            showError("تحميل المراجعات", readableMessage(error));
        }
    }

    private void applyProjectFilter() {
        String search = normalized(txtProjectSearch.getText());
        String type = cmbProjectTypeFilter.getValue();
        visibleProjects.setAll(allProjects.stream().filter(item -> {
            boolean matchesSearch = search.isEmpty() || normalized(item.getTitle()).contains(search)
                    || normalized(item.getOwnerName()).contains(search)
                    || String.valueOf(item.getProjectId()).contains(search);
            boolean matchesType = type == null || "الكل".equals(type)
                    || ("مشروع مقرر".equals(type) && "COURSE_PROJECT".equals(item.getProjectType().name()))
                    || ("مشروع تخرج".equals(type) && "GRADUATION_PROJECT".equals(item.getProjectType().name()));
            return matchesSearch && matchesType;
        }).toList());
    }

    private void showProject(ReviewQueueItem item) {
        if (item == null) {
            clearProjectDetails();
            return;
        }
        lblSelectedProjectTitle.setText(item.getTitle());
        lblSelectedProjectMeta.setText("#" + item.getProjectId() + " · "
                + arabicProjectType(item.getProjectType().name()) + " · "
                + item.getDepartmentName() + " · " + item.getOwnerName());
        txtProjectProblem.setText(item.getProblemStatement() == null
                ? "لا يوجد وصف للمشكلة." : item.getProblemStatement());
        chkProblemClarity.setSelected(false);
        chkDatasetsValid.setSelected(false);
        chkOwnershipProof.setSelected(false);
        chkFileIntegrity.setSelected(false);
        txtReviewComments.clear();
        clearAiReviewReport();
        setProjectActionsDisabled(false);
    }

    private void clearProjectDetails() {
        lblSelectedProjectTitle.setText("اختر مشروعاً من القائمة");
        lblSelectedProjectMeta.setText("ستظهر بيانات المشروع هنا قبل اتخاذ القرار.");
        txtProjectProblem.clear();
        txtReviewComments.clear();
        chkProblemClarity.setSelected(false);
        chkDatasetsValid.setSelected(false);
        chkOwnershipProof.setSelected(false);
        chkFileIntegrity.setSelected(false);
        clearAiReviewReport();
        setProjectActionsDisabled(true);
    }

    @FXML public void approveProject() { submitProjectDecision("APPROVE"); }
    @FXML public void requestProjectChanges() { submitProjectDecision("REQUEST_CHANGES"); }
    @FXML public void rejectProject() { submitProjectDecision("REJECT"); }

    // ---- AI reviewer assistant (additive, feature 2) ----
    // Builds a readiness report (score 0-100, missing items, near-duplicate
    // warning, suggested notes) and shows it. It changes nothing and
    // decides nothing; the reviewer still uses the three decision buttons.
    @FXML
    public void runAiReviewAssistant() {
        ReviewQueueItem selected = tblProjects.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("مساعد المراجعة", "اختر مشروعاً أولاً.");
            return;
        }
        try {
            ProjectDocumentation documentation = buildDocumentationForReview(selected);
            List<Project> published = loadPublishedForDuplicateCheck();
            IAiReviewAssistantService.ReadinessReport report =
                    aiReviewAssistant.assess(documentation, published);
            showAiReviewReport(report);
        } catch (RuntimeException error) {
            showError("مساعد المراجعة الذكي", "تعذر إنشاء تقرير الجاهزية: " + readableMessage(error)
                    + "\nقرارات المراجعة العادية ما زالت متاحة.");
        }
    }

    private ProjectDocumentation buildDocumentationForReview(ReviewQueueItem item) {
        // Prefer the full stored project (technologies, repository, team,
        // course) when the database is reachable; otherwise fall back to
        // the fields the queue itself shows. The report then scores only
        // what is actually documented — missing fields are reported as
        // missing, never invented.
        try {
            Project full = projectService.getProjectById(item.getProjectId());
            if (full != null) {
                return ProjectDocumentation.fromProject(full);
            }
        } catch (RuntimeException ignored) {
            // Fall through to the queue-item fallback below.
        }
        StoredProject basic = new StoredProject(item.getProjectId(), item.getTitle(),
                item.getProblemStatement(), item.getPublicationStatus(), item.getProjectType());
        return new ProjectDocumentation(basic, null, null, List.of(),
                item.getOwnerName() == null ? List.of() : List.of(item.getOwnerName()),
                null, null, null, -1, null, null, null, null, null, null);
    }

    private List<Project> loadPublishedForDuplicateCheck() {
        try {
            return projectService.getAllProjects().stream()
                    .filter(project -> project != null
                            && project.getPublicationStatus() == PublicationStatus.PUBLISHED)
                    .toList();
        } catch (RuntimeException ignored) {
            // Duplicate check is skipped; the readiness checklist still runs.
            return List.of();
        }
    }

    private void showAiReviewReport(IAiReviewAssistantService.ReadinessReport report) {
        lblAiReadinessScore.setText("درجة الجاهزية: " + report.score() + " من 100");
        lblAiReadinessScore.setVisible(true);
        lblAiReadinessScore.setManaged(true);
        boolean hasWarning = report.duplicateWarning() != null && !report.duplicateWarning().isBlank();
        lblAiDuplicateWarning.setText(hasWarning
                ? report.duplicateWarning()
                : "لا يوجد تشابه مرتفع مع مشروع منشور.");
        lblAiDuplicateWarning.setVisible(true);
        lblAiDuplicateWarning.setManaged(true);

        StringBuilder text = new StringBuilder();
        text.append("قائمة التحقق:\n");
        for (IAiReviewAssistantService.ChecklistItem item : report.checklist()) {
            text.append(item.passed() ? "✓ " : "✗ ").append(item.name())
                    .append(" (").append(item.weight()).append(") — ")
                    .append(item.note()).append("\n");
        }
        text.append("\nالعناصر الناقصة:\n");
        if (report.missingItems().isEmpty()) {
            text.append("لا يوجد — التوثيق مكتمل.\n");
        } else {
            report.missingItems().forEach(missing -> text.append("• ").append(missing).append("\n"));
        }
        text.append("\nملاحظات مقترحة:\n");
        report.suggestedNotes().forEach(note -> text.append("• ").append(note).append("\n"));
        text.append("\nهذا تقرير مساعد فقط — القرار النهائي (قبول / إعادة للتعديل / رفض) يبقى لك.");
        txtAiReviewReport.setText(text.toString());
        txtAiReviewReport.setVisible(true);
        txtAiReviewReport.setManaged(true);
    }

    private void clearAiReviewReport() {
        if (lblAiReadinessScore != null) {
            lblAiReadinessScore.setVisible(false);
            lblAiReadinessScore.setManaged(false);
            lblAiReadinessScore.setText("");
        }
        if (lblAiDuplicateWarning != null) {
            lblAiDuplicateWarning.setVisible(false);
            lblAiDuplicateWarning.setManaged(false);
            lblAiDuplicateWarning.setText("");
        }
        if (txtAiReviewReport != null) {
            txtAiReviewReport.setVisible(false);
            txtAiReviewReport.setManaged(false);
            txtAiReviewReport.setText("");
        }
    }

    private void submitProjectDecision(String decision) {
        ReviewQueueItem selected = tblProjects.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("المراجعة", "اختر مشروعاً أولاً.");
            return;
        }
        try {
            reviewService.submitProjectDecision(selected.getProjectId(), decision, txtReviewComments.getText(),
                    chkProblemClarity.isSelected(), chkDatasetsValid.isSelected(),
                    chkOwnershipProof.isSelected(), chkFileIntegrity.isSelected());
            showInfo("تم حفظ القرار", decision.equals("APPROVE")
                    ? "تم قبول المشروع."
                    : "تم حفظ قرار المراجعة وملاحظاتك.");
            refreshAll();
            clearProjectDetails();
        } catch (RuntimeException error) {
            showError("حفظ قرار المراجعة", readableMessage(error));
        }
    }

    @FXML
    public void handleBackToCatalog(ActionEvent event) {
        navigateTo(event, "/com/imtidad/view/ProjectListView.fxml", "IMTIDAD — Project workspace");
    }

    private void setProjectActionsDisabled(boolean disabled) {
        btnApproveProject.setDisable(disabled);
        btnRequestChanges.setDisable(disabled);
        btnRejectProject.setDisable(disabled);
        if (btnAiReviewAssistant != null) {
            btnAiReviewAssistant.setDisable(disabled);
        }
    }

    private void navigateTo(ActionEvent event, String fxmlPath, String title) {
        try {
            Parent root = FXMLLoader.load(getClass().getResource(fxmlPath));
            Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
            stage.getScene().setRoot(root);
            stage.setTitle(title);
            stage.setMaximized(true);
            stage.show();
        } catch (IOException error) {
            showError("الانتقال", readableMessage(error));
        }
    }

    private String arabicProjectType(String type) {
        return "GRADUATION_PROJECT".equals(type) ? "مشروع تخرج" : "مشروع مقرر";
    }

    private String formatDate(java.time.LocalDateTime value) {
        return value == null ? "—" : DATE.format(value);
    }

    private String normalized(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String readableMessage(Throwable error) {
        return error == null || error.getMessage() == null ? "حدث خطأ غير متوقع." : error.getMessage();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
