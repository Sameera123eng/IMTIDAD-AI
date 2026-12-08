package com.imtidad.contract;

import model.Project;
import model.ProjectDocumentation;

import java.util.List;

/**
 * AI reviewer-assistant contract (feature 2 of the IMTIDAD AI module).
 *
 * <p>The assistant reads a project's documentation and produces a
 * readiness report: a completeness checklist with a deterministic
 * 0-100 score, the missing items, a near-duplicate warning and
 * suggested review notes — all in Arabic. It is an assistant only:</p>
 *
 * <ul>
 *   <li>it NEVER approves, publishes, rejects or returns a project;</li>
 *   <li>it NEVER changes a project's status;</li>
 *   <li>the reviewer reads the report and makes the decision, exactly
 *       as in {@code ReviewService.submitProjectDecision}.</li>
 * </ul>
 *
 * <p>The checks are rules: every point in the score comes
 * from a named, weighted checklist item, and the duplicate warning is
 * TF-IDF cosine similarity above a stated threshold — similarity is
 * evidence the reviewer should look at, never proof of copying. When
 * an LLM API key is configured, one extra model-written suggested
 * note is appended; it never affects the score or any decision.</p>
 */
public interface IAiReviewAssistantService {

    /** Similarity at or above this value counts as a near-duplicate warning (not proof of copying). */
    double DUPLICATE_THRESHOLD = 0.45;

    /** One checklist item: its name, whether it passed, its weight in the score, and a short note. */
    record ChecklistItem(String name, boolean passed, int weight, String note) {
    }

    /** The readiness report. It contains no decision — the reviewer decides. */
    record ReadinessReport(int score, List<ChecklistItem> checklist, List<String> missingItems,
                           String duplicateWarning, double highestSimilarity,
                           String mostSimilarProjectTitle, List<String> suggestedNotes) {
    }

    /**
     * Assesses one project's documentation against the published
     * catalogue. The catalogue is used only to detect near-duplicates;
     * pass an empty list when no catalogue is available.
     */
    ReadinessReport assess(ProjectDocumentation documentation,
                           List<? extends Project> publishedProjects);
}
