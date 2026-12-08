package com.imtidad.service;

import com.imtidad.contract.IAiPassportService;
import com.imtidad.util.AiLlmClient;
import com.imtidad.util.AiTextUtil;
import model.Project;
import model.ProjectDocumentation;

import java.util.ArrayList;
import java.util.List;

/**
 * AI passport generator (AI feature 3).
 *
 * <p>Generates a first draft of a project's Project Passport from the
 * documentation the student actually wrote. Every field comes from a
 * stated rule below — nothing is invented, and when the documentation
 * does not contain the answer the field says so plainly instead of
 * guessing:</p>
 *
 * <ul>
 *   <li><b>whatWorks</b> — the student's own text when present; otherwise
 *       the first sentence of the solution, or, when the completion
 *       percentage is known, "المشروع مكتمل بنسبة X%".</li>
 *   <li><b>incompleteParts</b> — the student's own text when present;
 *       otherwise derived from the completion percentage ("مكتمل بنسبة
 *       X% — الجزء المتبقي غير موثق بعد").</li>
 *   <li><b>mainTechnologies</b> — the documented tech stack, or
 *       "غير محددة" when the student never listed one.</li>
 *   <li><b>sourceCodeAvailability</b> — the student's own value when
 *       present; otherwise PUBLIC when a repository link exists,
 *       ON_REQUEST when only a demo/documentation link exists, and
 *       UNAVAILABLE when there is no link at all.</li>
 *   <li><b>openForContinuation</b> — the student's own choice when
 *       present; otherwise true while the project is incomplete or has
 *       documented missing parts, false only when it is 100% complete
 *       with nothing missing.</li>
 *   <li><b>suggestedImprovements</b> — the student's own text when
 *       present; otherwise one suggestion per gap the rules found
 *       (no repository, no demo link, incomplete, near-duplicate,
 *       no technologies).</li>
 * </ul>
 *
 * <p>The same TF-IDF duplicate check as the reviewer assistant runs
 * here too (threshold {@link #DUPLICATE_THRESHOLD}): a high similarity
 * is a warning to look at, never proof of copying.</p>
 *
 * <p>The result is always a draft ({@code draft = true}). The student
 * or reviewer edits it before it is shown in the catalogue. Generation
 * is hybrid: when an LLM API key is configured (see
 * {@link AiLlmClient}), the suggested-improvements field is written by
 * the language model from the documentation alone; offline or without
 * a key, the deterministic rules above produce it instead. Duplicate
 * detection stays TF-IDF retrieval either way. Neither path can know
 * what the student never wrote.</p>
 */
public class AiPassportService implements IAiPassportService {

    @Override
    public GeneratedPassport generate(ProjectDocumentation documentation) {
        return generate(documentation, List.of());
    }

    @Override
    public GeneratedPassport generate(ProjectDocumentation documentation,
                                      List<? extends Project> publishedProjects) {
        if (documentation == null) {
            throw new IllegalArgumentException("لا يمكن توليد جواز لتوثيق فارغ.");
        }
        List<String> notes = new ArrayList<>();

        String whatWorks = deriveWhatWorks(documentation, notes);
        String incompleteParts = deriveIncompleteParts(documentation, notes);
        String mainTechnologies = deriveTechnologies(documentation, notes);
        String sourceCodeAvailability = deriveCodeAvailability(documentation, notes);
        boolean openForContinuation = deriveOpenForContinuation(documentation, notes);

        // Near-duplicate check against the published catalogue (never against itself).
        String duplicateWarning = null;
        String mostSimilarTitle = null;
        double similarityScore = 0.0;
        if (publishedProjects != null && !publishedProjects.isEmpty()) {
            int ownId = documentation.getProject() == null
                    ? -1 : documentation.getProject().getProjectId();
            List<? extends Project> others = publishedProjects.stream()
                    .filter(project -> project != null && project.getProjectId() != ownId)
                    .toList();
            AiSearchService search = new AiSearchService();
            List<com.imtidad.contract.IAiSearchService.SearchResult> ranked =
                    search.search(documentation.documentText(), others, 1);
            if (!ranked.isEmpty()) {
                com.imtidad.contract.IAiSearchService.SearchResult best = ranked.get(0);
                similarityScore = best.score();
                mostSimilarTitle = best.project().getTitle();
                if (similarityScore >= DUPLICATE_THRESHOLD) {
                    duplicateWarning = "تشابه مرتفع (" + formatScore(similarityScore)
                            + ") مع المشروع المنشور «" + mostSimilarTitle + "»."
                            + " وضّح الفرق بين المشروعين في الجواز قبل النشر — التشابه وحده ليس دليل نسخ.";
                    notes.add("كشف التكرار: تشابه " + formatScore(similarityScore)
                            + " مع «" + mostSimilarTitle + "» (العتبة " + DUPLICATE_THRESHOLD + ").");
                }
            }
        }

        String suggestedImprovements = deriveImprovements(documentation, duplicateWarning, notes);

        return new GeneratedPassport(whatWorks, incompleteParts, mainTechnologies,
                sourceCodeAvailability, openForContinuation, suggestedImprovements,
                duplicateWarning, mostSimilarTitle, similarityScore, true, List.copyOf(notes));
    }

    private String deriveWhatWorks(ProjectDocumentation doc, List<String> notes) {
        if (hasText(doc.getWhatWorks(), 3)) {
            notes.add("ما الذي يعمل: من نص الطالب نفسه.");
            return doc.getWhatWorks().trim();
        }
        if (doc.getCompletionPercentage() >= 80) {
            notes.add("ما الذي يعمل: مستنتج من نسبة الاكتمال (" + doc.getCompletionPercentage() + "%).");
            return "المشروع مكتمل بنسبة " + doc.getCompletionPercentage()
                    + "% — الوظائف الأساسية الموثقة في وصف الحل تعمل.";
        }
        if (hasText(doc.getSolutionDescription(), 10)) {
            notes.add("ما الذي يعمل: أول جملة من وصف الحل الذي كتبه الطالب.");
            return AiTextUtil.firstSentence(doc.getSolutionDescription(), 200);
        }
        notes.add("ما الذي يعمل: لم يوثّق الطالب ذلك بعد — الحقل يحتاج تحريراً.");
        return "غير موثق بعد — اكتب الوظائف التي تعمل فعلاً في المشروع.";
    }

    private String deriveIncompleteParts(ProjectDocumentation doc, List<String> notes) {
        if (hasText(doc.getIncompleteParts(), 3)) {
            notes.add("الأجزاء الناقصة: من نص الطالب نفسه.");
            return doc.getIncompleteParts().trim();
        }
        if (doc.getCompletionPercentage() >= 0 && doc.getCompletionPercentage() < 100) {
            notes.add("الأجزاء الناقصة: مستنتجة من نسبة الاكتمال.");
            return "المشروع مكتمل بنسبة " + doc.getCompletionPercentage()
                    + "% — الجزء المتبقي (" + (100 - doc.getCompletionPercentage())
                    + "%) غير موثق بعد، راجع وصف الحل وحدد ما بقي.";
        }
        if (doc.getCompletionPercentage() == 100) {
            notes.add("الأجزاء الناقصة: نسبة الاكتمال 100% ولا نص من الطالب.");
            return "لم تُوثَّق أجزاء ناقصة — راجع وصف الحل للتأكد قبل النشر.";
        }
        notes.add("الأجزاء الناقصة: لا نسبة اكتمال ولا نص من الطالب — الحقل يحتاج تحريراً.");
        return "غير موثقة بعد — اكتب الأجزاء التي لم تكتمل وما الذي ينقصها.";
    }

    private String deriveTechnologies(ProjectDocumentation doc, List<String> notes) {
        if (!doc.getTechnologies().isEmpty()) {
            notes.add("التقنيات: من قائمة التقنيات الموثقة.");
            return String.join("، ", doc.getTechnologies());
        }
        notes.add("التقنيات: الطالب لم يحدد أي تقنية — الحقل يحتاج تحريراً.");
        return "غير محددة — أضف التقنيات المستخدمة في المشروع.";
    }

    private String deriveCodeAvailability(ProjectDocumentation doc, List<String> notes) {
        if (hasText(doc.getSourceCodeAvailability(), 3)) {
            notes.add("توفر الكود: من اختيار الطالب نفسه.");
            return doc.getSourceCodeAvailability().trim().toUpperCase(java.util.Locale.ROOT);
        }
        if (hasText(doc.getRepositoryUrl(), 4)) {
            notes.add("توفر الكود: يوجد رابط مستودع، فاعتُبر PUBLIC.");
            return "PUBLIC";
        }
        if (hasText(doc.getDemoUrl(), 4) || hasText(doc.getDocumentationUrl(), 4)) {
            notes.add("توفر الكود: لا يوجد مستودع، لكن يوجد رابط تجربة/توثيق، فاعتُبر ON_REQUEST.");
            return "ON_REQUEST";
        }
        notes.add("توفر الكود: لا يوجد أي رابط، فاعتُبر UNAVAILABLE.");
        return "UNAVAILABLE";
    }

    private boolean deriveOpenForContinuation(ProjectDocumentation doc, List<String> notes) {
        if (doc.getOpenForContinuation() != null) {
            notes.add("مفتوح للاستكمال: من اختيار الطالب نفسه.");
            return doc.getOpenForContinuation();
        }
        if (doc.getCompletionPercentage() == 100 && !hasText(doc.getIncompleteParts(), 3)) {
            notes.add("مفتوح للاستكمال: المشروع مكتمل 100% ولا أجزاء ناقصة موثقة، فاعتُبر مغلقاً.");
            return false;
        }
        notes.add("مفتوح للاستكمال: المشروع غير مكتمل أو فيه أجزاء ناقصة، فاعتُبر مفتوحاً.");
        return true;
    }

    private String deriveImprovements(ProjectDocumentation doc, String duplicateWarning,
                                       List<String> notes) {
        if (hasText(doc.getSuggestedImprovements(), 3)) {
            notes.add("التحسينات المقترحة: من نص الطالب نفسه.");
            return doc.getSuggestedImprovements().trim();
        }
        // Hybrid generation: LLM when configured, rules otherwise.
        AiLlmClient llm = new AiLlmClient();
        if (llm.isConfigured()) {
            java.util.Optional<String> generated = llm.ask(
                    "أنت مساعد أكاديمي يكتب بالعربية الفصحى البسيطة. "
                            + "اعتمد فقط على توثيق المشروع المعطى، ولا تخترع أي معلومة غير موجودة فيه.",
                    "اكتب فقرة قصيرة واحدة (3 إلى 5 جمل) من التحسينات المستقبلية المقترحة لهذا المشروع الطلابي، "
                            + "مبنية فقط على التوثيق التالي:\n" + documentationSummary(doc, duplicateWarning));
            if (generated.isPresent()) {
                notes.add("التحسينات المقترحة: مولّدة بنموذج لغوي (" + llm.modelName()
                        + ") من التوثيق فقط — مسودة قابلة للتحرير.");
                return generated.get();
            }
            notes.add("التحسينات المقترحة: تعذّر الوصول إلى النموذج اللغوي، فاستُخدمت القواعد الاحتياطية.");
        }
        List<String> suggestions = new ArrayList<>();
        if (!hasText(doc.getRepositoryUrl(), 4)) {
            suggestions.add("انشر الكود في مستودع عام واربطه بالمشروع");
        }
        if (!hasText(doc.getDemoUrl(), 4)) {
            suggestions.add("أضف رابط تجربة حية أو فيديو توضيحي للمشروع");
        }
        if (doc.getCompletionPercentage() >= 0 && doc.getCompletionPercentage() < 100) {
            suggestions.add("أكمل الأجزاء الناقصة وحدّث نسبة الاكتمال");
        }
        if (doc.getTechnologies().isEmpty()) {
            suggestions.add("حدد التقنيات المستخدمة في المشروع");
        }
        if (duplicateWarning != null) {
            suggestions.add("وضّح الفرق عن أقرب مشروع مشابه في وصف المشكلة والحل");
        }
        if (suggestions.isEmpty()) {
            suggestions.add("أضف تحسينات مستقبلية مقترحة: الأداء، والواجهة، والتقارير، ودعم لغات إضافية");
        }
        notes.add("التحسينات المقترحة: مولّدة من الفجوات المكتشفة (" + suggestions.size() + " اقتراحات).");
        return String.join("؛ ", suggestions) + ".";
    }

    /** Plain-text summary of the documentation, used only as LLM input. */
    private static String documentationSummary(ProjectDocumentation doc, String duplicateWarning) {
        StringBuilder text = new StringBuilder();
        if (doc.getProject() != null) {
            appendField(text, "العنوان", doc.getProject().getTitle());
            appendField(text, "المشكلة", doc.getProject().getProblemStatement());
        }
        appendField(text, "الملخص", doc.getSummary());
        appendField(text, "الحل", doc.getSolutionDescription());
        appendField(text, "التقنيات", String.join("، ", doc.getTechnologies()));
        appendField(text, "ما الذي يعمل", doc.getWhatWorks());
        appendField(text, "الأجزاء الناقصة", doc.getIncompleteParts());
        if (doc.getCompletionPercentage() >= 0) {
            appendField(text, "نسبة الاكتمال", doc.getCompletionPercentage() + "%");
        }
        appendField(text, "تحذير التشابه", duplicateWarning);
        return text.toString();
    }

    private static void appendField(StringBuilder text, String label, String value) {
        if (value != null && !value.isBlank()) {
            text.append(label).append(": ").append(value.trim()).append('\n');
        }
    }

    private static boolean hasText(String value, int minLength) {
        return value != null && value.trim().length() >= minLength;
    }

    private static String formatScore(double score) {
        return String.format(java.util.Locale.ROOT, "%.2f", score);
    }
}
