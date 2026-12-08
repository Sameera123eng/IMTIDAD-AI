package com.imtidad.contract;

import model.Project;
import model.ProjectDocumentation;

import java.util.List;
import java.util.Optional;

/**
 * AI search contract (feature 1 of the IMTIDAD AI module).
 *
 * <p>Semantic search over published projects, in Arabic, plus a
 * continuation recommender. Retrieval is classical TF-IDF +
 * cosine similarity ({@code AiTextUtil}) — deterministic and offline;
 * the module's LLM generation lives in the passport and reviewer
 * features, not in ranking.
 * Scores are similarity scores in [0, 1], not judgements of quality:
 * a high score means "the texts are about the same thing".</p>
 */
public interface IAiSearchService {

    /** One ranked search hit, with its similarity score and a human-readable reason. */
    record SearchResult(Project project, double score, String reason) {
    }

    /** The best project to continue, with why it was chosen and what is still missing in it. */
    record ContinuationRecommendation(Project project, double score, String reason,
                                      List<String> missingParts) {
    }

    /**
     * Ranks published projects by TF-IDF cosine similarity to the Arabic
     * query. Returns at most {@code topK} results with a score above 0,
     * best first. An empty query or an empty list returns an empty list.
     */
    List<SearchResult> search(String arabicQuery, List<? extends Project> publishedProjects, int topK);

    /**
     * Recommends the single best published project to continue from a
     * student's interest text. Empty when nothing is similar enough.
     * This is a recommendation, not an assignment: the student still
     * files a continuation request and the owner still approves it.
     */
    Optional<ContinuationRecommendation> recommendContinuation(
            String studentInterest, List<? extends Project> publishedProjects);

    /**
     * Ranks documented projects as continuation candidates. A project
     * marked open for continuation is boosted by +0.10 and one marked
     * closed is penalised by -0.10, so the ranking reflects both
     * similarity and real availability. Scores are clamped to [0, 1].
     */
    List<ContinuationRecommendation> recommendContinuations(
            String studentInterest, List<ProjectDocumentation> documentedProjects, int topK);
}
