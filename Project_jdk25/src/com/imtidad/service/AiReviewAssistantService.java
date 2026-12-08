package com.imtidad.service;

import com.imtidad.contract.IAiReviewAssistantService;
import com.imtidad.util.AiLlmClient;
import com.imtidad.util.AiTextUtil;
import model.Project;
import model.ProjectDocumentation;

import java.util.ArrayList;
import java.util.List;

/**
 * AI reviewer assistant (AI feature 2).
 *
 * <p>Reads a project's documentation and produces a readiness report
 * for the reviewer. The score is a deterministic sum of nine weighted
 * checklist items (total 100) — there is no hidden model and no
 * judgement call inside the code:</p>
 *
 * <table>
 *   <tr><td>العنوان واضح (3 أحرف فأكثر)</td><td>10</td></tr>
 *   <tr><td>ملخص (20 حرفاً فأكثر)</td><td>10</td></tr>
 *   <tr><td>وصف المشكلة (20 حرفاً فأكثر)</td><td>15</td></tr>
 *   <tr><td>وصف الحل (20 حرفاً فأكثر)</td><td>15</td></tr>
 *   <tr><td>فريق (عضو واحد على الأقل)</td><td>10</td></tr>
 *   <tr><td>تقنيات (تقنية واحدة على الأقل)</td><td>10</td></tr>
 *   <tr><td>رابط مستودع الكود</td><td>10</td></tr>
 *   <tr><td>جواز المشروع مكتمل (الحقول الأربعة)</td><td>10</td></tr>
 *   <tr><td>رابط تجربة أو توثيق</td><td>10</td></tr>
 * </table>
 *
 * <p>Near-duplicate detection compares the documentation with every
 * published project using TF-IDF cosine similarity. A score at or
 * above {@link #DUPLICATE_THRESHOLD} (0.45) produces a warning naming
 * the most similar project. Similarity is a reason for the reviewer
 * to look — two projects can legitimately resemble each other (same
 * course, same stack) — it is never proof of copying.</p>
 *
 * <p>When an LLM API key is configured (see {@link AiLlmClient}), one
 * extra suggested note written by the language model is appended,
 * grounded only in the documentation and the checklist result. The
 * score, checklist and duplicate logic never change, and offline or
 * without a key the report is exactly the deterministic one.</p>
 *
 * <p><b>This service never decides.</b> It has no approve / publish /
 * reject method and it changes no status. The reviewer reads the
 * report and decides in {@code ReviewService}, as before.</p>
 */
public class AiReviewAssistantService implements IAiReviewAssistantService {

    private static final int MIN_TITLE_LENGTH = 3;
    private static final int MIN_TEXT_LENGTH = 20;

    @Override
    public ReadinessReport assess(ProjectDocumentation documentation,
                                  List<? extends Project> publishedProjects) {
        if (documentation == null) {
            throw new IllegalArgumentException("لا يمكن تقييم توثيق فارغ.");
        }

        List<ChecklistItem> checklist = new ArrayList<>();
        List<String> missingItems = new ArrayList<>();

        check(checklist, missingItems, "العنوان واضح",
                documentation.getProject() != null
                        && documentation.getProject().getTitle() != null
                        && documentation.getProject().getTitle().trim().length() >= MIN_TITLE_LENGTH,
                10, "اكتب عنواناً واضحاً للمشروع (3 أحرف فأكثر).");
        check(checklist, missingItems, "الملخص",
                hasText(documentation.getSummary(), MIN_TEXT_LENGTH),
                10, "أضف ملخصاً للمشروع (20 حرفاً فأكثر).");
        check(checklist, missingItems, "وصف المشكلة",
                hasText(documentation.getProject() == null
                        ? null : documentation.getProject().getProblemStatement(), MIN_TEXT_LENGTH),
                15, "وضّح المشكلة التي يحلها المشروع (20 حرفاً فأكثر).");
        check(checklist, missingItems, "وصف الحل",
                hasText(documentation.getSolutionDescription(), MIN_TEXT_LENGTH),
                15, "اشرح الحل وكيف يعمل (20 حرفاً فأكثر).");
        check(checklist, missingItems, "أعضاء الفريق",
                !documentation.getTeamMembers().isEmpty(),
                10, "أضف عضواً واحداً على الأقل في الفريق.");
        check(checklist, missingItems, "التقنيات",
                !documentation.getTechnologies().isEmpty(),
                10, "حدد تقنية واحدة على الأقل استخدمها المشروع.");
        check(checklist, missingItems, "رابط مستودع الكود",
                hasText(documentation.getRepositoryUrl(), 4),
                10, "أضف رابط مستودع GitHub للكود.");
        check(checklist, missingItems, "جواز المشروع مكتمل",
                hasText(documentation.getWhatWorks(), 3)
                        && hasText(documentation.getIncompleteParts(), 3)
                        && hasText(documentation.getSourceCodeAvailability(), 3)
                        && hasText(documentation.getSuggestedImprovements(), 3),
                10, "أكمل حقول جواز المشروع الأربعة: ما الذي يعمل، وما الناقص، وتوفر الكود، والتحسينات المقترحة.");
        check(checklist, missingItems, "رابط تجربة أو توثيق",
                hasText(documentation.getDemoUrl(), 4)
                        || hasText(documentation.getDocumentationUrl(), 4),
                10, "أضف رابط تجربة حية أو توثيق للمشروع.");

        int score = checklist.stream()
                .filter(ChecklistItem::passed)
                .mapToInt(ChecklistItem::weight)
                .sum();

        // Near-duplicate check: compare with published projects, never with itself.
        String duplicateWarning = null;
        double highestSimilarity = 0.0;
        String mostSimilarTitle = null;
        if (publishedProjects != null && !publishedProjects.isEmpty()) {
            int ownId = documentation.getProject() == null
                    ? -1 : documentation.getProject().getProjectId();
            List<? extends Project> others = publishedProjects.stream()
                    .filter(project -> project != null && project.getProjectId() != ownId)
                    .toList();
            List<SimilarHit> hits = searchSimilar(documentation, others);
            if (!hits.isEmpty()) {
                SimilarHit best = hits.get(0);
                highestSimilarity = best.score();
                mostSimilarTitle = best.title();
                if (highestSimilarity >= DUPLICATE_THRESHOLD) {
                    duplicateWarning = "تشابه مرتفع (" + formatScore(highestSimilarity)
                            + ") مع المشروع المنشور «" + mostSimilarTitle + "»."
                            + " راجع المشروعين ووضّح الفرق بينهما قبل النشر — التشابه وحده ليس دليل نسخ.";
                }
            }
        }

        List<String> suggestedNotes = new ArrayList<>();
        for (String missing : missingItems) {
            suggestedNotes.add(missing);
        }
        if (duplicateWarning != null) {
            suggestedNotes.add(duplicateWarning);
        }
        if (score < 60) {
            suggestedNotes.add("درجة الجاهزية " + score + " من 100 — لا ترسل المشروع للمراجعة قبل إكمال العناصر الناقصة أعلاه.");
        } else if (score < 90) {
            suggestedNotes.add("درجة الجاهزية " + score + " من 100 — المشروع قريب من الاكتمال، أكمل العناصر المتبقية فقط.");
        } else {
            suggestedNotes.add("درجة الجاهزية " + score + " من 100 — التوثيق مكتمل، والقرار النهائي يبقى للمراجع.");
        }

        // Optional LLM note: appended only, never affects score or decision.
        AiLlmClient llm = new AiLlmClient();
        if (llm.isConfigured()) {
            llm.ask("أنت مساعد مراجعة أكاديمي يكتب بالعربية الفصحى البسيطة. "
                            + "اعتمد فقط على التوثيق المعطى، ولا تخترع معلومات، ولا تتخذ قرار قبول أو رفض.",
                    "اكتب ملاحظة مراجعة واحدة قصيرة (جملتان كحد أقصى) عن أهم ما يجب أن ينتبه له المراجع "
                            + "في هذا المشروع. درجة الجاهزية المحسوبة بالقواعد: " + score + " من 100. "
                            + "العناصر الناقصة: " + (missingItems.isEmpty() ? "لا شيء" : String.join("؛ ", missingItems))
                            + "\nالتوثيق:\n" + documentation.documentText())
                    .ifPresent(note -> suggestedNotes.add(
                            "ملاحظة النموذج اللغوي (" + llm.modelName() + "): " + note));
        }

        return new ReadinessReport(score, List.copyOf(checklist), List.copyOf(missingItems),
                duplicateWarning, highestSimilarity, mostSimilarTitle, List.copyOf(suggestedNotes));
    }

    private void check(List<ChecklistItem> checklist, List<String> missingItems,
                       String name, boolean passed, int weight, String missingNote) {
        checklist.add(new ChecklistItem(name, passed, weight,
                passed ? "مكتمل." : missingNote));
        if (!passed) {
            missingItems.add(missingNote);
        }
    }

    private static boolean hasText(String value, int minLength) {
        return value != null && value.trim().length() >= minLength;
    }

    /**
     * Similarity ranking kept inside this class so the assistant does
     * not depend on the search service's result type. The ranking itself
     * is the same TF-IDF cosine similarity from {@link AiTextUtil}.
     */
    private List<SimilarHit> searchSimilar(
            ProjectDocumentation documentation, List<? extends Project> others) {
        List<String> documents = new ArrayList<>();
        for (Project project : others) {
            documents.add(AiSearchService.documentText(project));
        }
        if (documents.isEmpty() || AiTextUtil.isBlank(documentation.documentText())) {
            return List.of();
        }
        java.util.Map<String, Double> idf = AiTextUtil.computeIdf(documents);
        java.util.Map<String, Double> queryVector =
                AiTextUtil.vectorize(documentation.documentText(), idf);
        List<SimilarHit> hits = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            double score = AiTextUtil.cosineSimilarity(
                    queryVector, AiTextUtil.vectorize(documents.get(i), idf));
            if (score > 0.0) {
                hits.add(new SimilarHit(others.get(i).getTitle(), score));
            }
        }
        hits.sort((a, b) -> Double.compare(b.score(), a.score()));
        return hits;
    }

    private static String formatScore(double score) {
        return String.format(java.util.Locale.ROOT, "%.2f", score);
    }

    /** One similar published project, used only inside the duplicate check. */
    private record SimilarHit(String title, double score) {
    }
}
