package com.imtidad.contract;

import model.Project;
import model.ProjectDocumentation;

import java.util.List;

/**
 * AI passport-generation contract (feature 3 of the IMTIDAD AI module).
 *
 * <p>Generates a first draft of a project's Project Passport from its
 * documentation: what currently works, incomplete parts, main
 * technologies, source-code availability, whether it is open for
 * continuation, and suggested future improvements. Every field is
 * produced by a stated rule (see {@code AiPassportService}) from the
 * documentation the student actually wrote — nothing is invented from
 * thin air, and every generated value is marked as a draft.</p>
 *
 * <p>Honest limits: generation is hybrid — an LLM writes the
 * suggested-improvements field when an API key is configured
 * (AiLlmClient), deterministic rules produce it otherwise — plus
 * TF-IDF duplicate detection. It can summarise and derive what is
 * already in the documentation; it cannot know what the student
 * never wrote.
 * The generated passport is a draft the student or reviewer edits
 * before it is shown in the catalogue — it is never published as-is
 * and never replaces the student's own words.</p>
 */
public interface IAiPassportService {

    /** Similarity at or above this value counts as a near-duplicate warning (not proof of copying). */
    double DUPLICATE_THRESHOLD = 0.45;

    /** A generated passport draft, with one derivation note per field explaining where it came from. */
    record GeneratedPassport(String whatWorks, String incompleteParts, String mainTechnologies,
                             String sourceCodeAvailability, boolean openForContinuation,
                             String suggestedImprovements, String duplicateWarning,
                             String mostSimilarProjectTitle, double similarityScore,
                             boolean draft, List<String> derivationNotes) {
    }

    /** Generates a passport draft from documentation alone (no duplicate check). */
    GeneratedPassport generate(ProjectDocumentation documentation);

    /** Generates a passport draft, with a near-duplicate check against the published catalogue. */
    GeneratedPassport generate(ProjectDocumentation documentation,
                               List<? extends Project> publishedProjects);
}
