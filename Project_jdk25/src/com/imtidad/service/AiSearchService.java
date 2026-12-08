package com.imtidad.service;

import com.imtidad.contract.IAiSearchService;
import com.imtidad.util.AiTextUtil;
import model.Project;
import model.ProjectDocumentation;
import model.PublicationStatus;
import model.StoredProject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Arabic semantic search + continuation recommender (AI feature 1).
 *
 * <p>Algorithm: TF-IDF + cosine similarity, built by {@link AiTextUtil}
 * over each project's title, problem statement, summary, solution,
 * technologies and course. The IDF is computed from the published
 * catalogue itself, so a rare term (a specific technology or domain
 * word) weighs more than a word that appears in every project. A
 * student can therefore search in plain Arabic — "أبغى مشروع إدارة
 * مستشفى بلغة جافا" — instead of guessing exact keywords, and the
 * recommender can point at the published project whose text is closest
 * to the student's interest.</p>
 *
 * <p>What this is not: it does not "understand" a project, it does not
 * judge quality, and a high score only means the texts are about the
 * same thing. Continuation still requires a request and the owner's
 * approval through {@link LineageService}.</p>
 */
public class AiSearchService implements IAiSearchService {

    private static final double OPEN_FOR_CONTINUATION_BOOST = 0.10;
    private static final double CLOSED_FOR_CONTINUATION_PENALTY = 0.10;

    @Override
    public List<SearchResult> search(String arabicQuery, List<? extends Project> publishedProjects, int topK) {
        if (AiTextUtil.isBlank(arabicQuery) || publishedProjects == null || publishedProjects.isEmpty()) {
            return List.of();
        }
        int limit = topK <= 0 ? 5 : topK;

        List<String> documents = new ArrayList<>();
        for (Project project : publishedProjects) {
            documents.add(documentText(project));
        }
        Map<String, Double> idf = AiTextUtil.computeIdf(documents);
        Map<String, Double> queryVector = AiTextUtil.vectorize(arabicQuery, idf);

        List<SearchResult> results = new ArrayList<>();
        for (int i = 0; i < publishedProjects.size(); i++) {
            Project project = publishedProjects.get(i);
            double score = AiTextUtil.cosineSimilarity(
                    queryVector, AiTextUtil.vectorize(documents.get(i), idf));
            if (score <= 0.0) {
                continue;
            }
            List<String> shared = AiTextUtil.topSharedTerms(arabicQuery, documents.get(i), 3);
            String reason = shared.isEmpty()
                    ? "تشابه دلالي " + formatScore(score) + " مع وصف المشروع."
                    : "تشابه دلالي " + formatScore(score) + " — كلمات مشتركة: " + String.join("، ", shared) + ".";
            results.add(new SearchResult(project, score, reason));
        }
        results.sort(Comparator.comparingDouble(SearchResult::score).reversed());
        return results.size() > limit ? results.subList(0, limit) : results;
    }

    @Override
    public Optional<ContinuationRecommendation> recommendContinuation(
            String studentInterest, List<? extends Project> publishedProjects) {
        if (publishedProjects == null) {
            return Optional.empty();
        }
        List<? extends Project> publishedOnly = publishedProjects.stream()
                .filter(project -> project != null
                        && project.getPublicationStatus() == PublicationStatus.PUBLISHED)
                .toList();
        List<SearchResult> ranked = search(studentInterest, publishedOnly, 1);
        if (ranked.isEmpty()) {
            return Optional.empty();
        }
        SearchResult best = ranked.get(0);
        String reason = best.reason()
                + " تحقق من جواز المشروع لمعرفة الأجزاء الناقصة قبل إرسال طلب الاستكمال،"
                + " فالاستكمال يحتاج موافقة صاحب المشروع الأصلي.";
        return Optional.of(new ContinuationRecommendation(
                best.project(), best.score(), reason,
                List.of("راجع جواز المشروع: ما الذي يعمل، وما الناقص، وهل الكود متاح؟")));
    }

    @Override
    public List<ContinuationRecommendation> recommendContinuations(
            String studentInterest, List<ProjectDocumentation> documentedProjects, int topK) {
        if (AiTextUtil.isBlank(studentInterest) || documentedProjects == null || documentedProjects.isEmpty()) {
            return List.of();
        }
        int limit = topK <= 0 ? 5 : topK;

        List<ProjectDocumentation> usable = documentedProjects.stream()
                .filter(doc -> doc != null && doc.getProject() != null
                        && doc.getProject().getPublicationStatus() == PublicationStatus.PUBLISHED)
                .toList();
        if (usable.isEmpty()) {
            return List.of();
        }
        List<String> documents = new ArrayList<>();
        for (ProjectDocumentation doc : usable) {
            documents.add(doc.documentText());
        }
        Map<String, Double> idf = AiTextUtil.computeIdf(documents);
        Map<String, Double> queryVector = AiTextUtil.vectorize(studentInterest, idf);

        List<ContinuationRecommendation> recommendations = new ArrayList<>();
        for (int i = 0; i < usable.size(); i++) {
            ProjectDocumentation doc = usable.get(i);
            double score = AiTextUtil.cosineSimilarity(
                    queryVector, AiTextUtil.vectorize(documents.get(i), idf));
            if (score <= 0.0) {
                continue;
            }
            // Availability matters as much as similarity: a project the
            // student cannot continue is a bad recommendation, however
            // similar its text is.
            if (Boolean.TRUE.equals(doc.getOpenForContinuation())) {
                score += OPEN_FOR_CONTINUATION_BOOST;
            } else if (Boolean.FALSE.equals(doc.getOpenForContinuation())) {
                score -= CLOSED_FOR_CONTINUATION_PENALTY;
            }
            score = Math.max(0.0, Math.min(1.0, score));

            List<String> missingParts = missingPartsOf(doc);
            List<String> shared = AiTextUtil.topSharedTerms(studentInterest, documents.get(i), 3);
            String reason = "تشابه دلالي " + formatScore(score)
                    + (shared.isEmpty() ? "." : " — كلمات مشتركة: " + String.join("، ", shared) + ".")
                    + (Boolean.TRUE.equals(doc.getOpenForContinuation())
                            ? " المشروع مفتوح للاستكمال."
                            : Boolean.FALSE.equals(doc.getOpenForContinuation())
                                    ? " تنبيه: المشروع غير مفتوح للاستكمال حسب جوازه."
                                    : " لم يحدد صاحبه بعد ما إذا كان مفتوحاً للاستكمال.");
            recommendations.add(new ContinuationRecommendation(
                    doc.getProject(), score, reason, missingParts));
        }
        recommendations.sort(Comparator.comparingDouble(ContinuationRecommendation::score).reversed());
        return recommendations.size() > limit ? recommendations.subList(0, limit) : recommendations;
    }

    /** Searchable text of a stored project, including its tech stack and course. */
    static String documentText(Project project) {
        if (project == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        appendText(text, project.getTitle());
        appendText(text, project.getProblemStatement());
        if (project instanceof StoredProject stored) {
            appendText(text, stored.getTechStack());
            appendText(text, stored.getCourseName());
            appendText(text, stored.getDepartment());
        } else if (project instanceof model.CourseProject course) {
            appendText(text, course.getTechStack() == null ? "" : String.join(" ", course.getTechStack()));
            appendText(text, course.getCourseName());
            appendText(text, course.getDepartment());
        } else if (project instanceof model.GraduationProject graduation) {
            appendText(text, graduation.getTechStack() == null ? "" : String.join(" ", graduation.getTechStack()));
            appendText(text, graduation.getDepartment());
        }
        return text.toString();
    }

    private static List<String> missingPartsOf(ProjectDocumentation doc) {
        if (doc.getIncompleteParts() != null && !doc.getIncompleteParts().isBlank()) {
            List<String> parts = new ArrayList<>();
            for (String part : doc.getIncompleteParts().split("[;؛\\n]")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    parts.add(trimmed);
                }
            }
            if (!parts.isEmpty()) {
                return parts;
            }
        }
        if (doc.getCompletionPercentage() >= 0 && doc.getCompletionPercentage() < 100) {
            return List.of("المشروع مكتمل بنسبة " + doc.getCompletionPercentage()
                    + "% — الجزء المتبقي غير موثق بعد، راجع جواز المشروع.");
        }
        return List.of("راجع جواز المشروع: ما الذي يعمل، وما الناقص، وهل الكود متاح؟");
    }

    private static void appendText(StringBuilder target, String value) {
        if (value != null && !value.isBlank()) {
            if (target.length() > 0) {
                target.append(' ');
            }
            target.append(value.trim());
        }
    }

    private static String formatScore(double score) {
        return String.format(java.util.Locale.ROOT, "%.2f", score);
    }
}
