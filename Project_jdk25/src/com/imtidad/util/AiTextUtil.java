package com.imtidad.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Arabic text utilities for the IMTIDAD AI module.
 *
 * <p>Honest scope: this is classical information retrieval, not a large
 * language model. It normalises Arabic text (alef / hamza / ya /
 * ta-marbuta, diacritics, tatweel), removes Arabic and English stopwords,
 * applies a light prefix strip ("ال", "وال"), and builds TF-IDF vectors
 * whose similarity is measured with cosine similarity. Everything runs
 * offline, in plain Java, with no external API and no API key.</p>
 *
 * <p>Why this works for IMTIDAD: project titles, problem statements and
 * technology names are short Arabic texts. TF-IDF + cosine similarity
 * answers the real question "which published project is this text most
 * like?" well enough to power semantic search, continuation
 * recommendations and near-duplicate warnings — without pretending to
 * "understand" the projects the way an LLM would.</p>
 */
public final class AiTextUtil {

    /** Arabic and English stopwords: words that carry no search meaning. */
    private static final Set<String> STOPWORDS = Set.of(
            // Arabic stopwords
            "في", "من", "الي", "على", "ان", "ما", "لا", "لم", "لن", "هذا", "هذه",
            "ذلك", "تلك", "هو", "هي", "هم", "هن", "نحن", "انا", "انت", "انتم",
            "كان", "كانت", "يكون", "تكون", "مع", "عن", "بعد", "قبل", "عند",
            "بين", "دون", "غير", "كل", "بعض", "اي", "الذي", "التي", "الذين",
            "كما", "لكن", "ثم", "او", "هل", "كيف", "ماذا", "لماذا", "حيث",
            "عندما", "بينما", "اذا", "قد", "لقد", "سوف", "ايضا", "جدا",
            "فقط", "حتى", "منذ", "خلال", "نحو", "حول", "امام", "خلف",
            "فوق", "تحت", "داخل", "خارج", "بسبب", "رغم", "انه", "انها",
            "الى", "لدى", "لدي", "يوجد", "يتم", "تم", "يجب", "يمكن",
            // English stopwords
            "the", "a", "an", "of", "to", "in", "and", "or", "for", "with",
            "by", "on", "is", "are", "was", "were", "be", "been", "it", "its",
            "this", "that", "these", "those", "as", "at", "from", "into");

    private AiTextUtil() {
        // Utility class: no instances.
    }

    /** Returns true for null, empty or whitespace-only text. */
    public static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    /**
     * Normalises Arabic text so that the same word written in different
     * forms matches: أ/إ/آ/ٱ become ا, ة becomes ه, ى becomes ي, ؤ becomes و,
     * ئ becomes ي, diacritics and tatweel are removed, Latin letters are
     * lower-cased, and punctuation becomes a space.
     */
    public static String normalizeArabic(String text) {
        if (text == null) {
            return "";
        }
        String normalized = text
                .replaceAll("[\\u064B-\\u0652\\u0670]", "") // diacritics
                .replace("\u0640", "")                      // tatweel ـ
                .replaceAll("[أإآٱ]", "ا")
                .replace("ة", "ه")
                .replace("ى", "ي")
                .replace("ؤ", "و")
                .replace("ئ", "ي")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\u0600-\\u06FF ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return normalized;
    }

    /**
     * Splits normalised text into search tokens: stopwords and tokens
     * shorter than two letters are dropped, and a leading "ال" (or "وال")
     * is stripped so that "المشروع" and "مشروع" count as the same word.
     */
    public static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        if (isBlank(text)) {
            return tokens;
        }
        for (String raw : normalizeArabic(text).split(" ")) {
            if (raw.isEmpty()) {
                continue;
            }
            String token = raw;
            if (token.startsWith("وال") && token.length() > 4) {
                token = token.substring(3);
            } else if (token.startsWith("ال") && token.length() > 3) {
                token = token.substring(2);
            } else if (token.startsWith("و") && token.length() > 3) {
                token = token.substring(1);
            }
            if (token.length() < 2 || STOPWORDS.contains(token)) {
                continue;
            }
            tokens.add(token);
        }
        return tokens;
    }

    /** Term frequencies (token -&gt; count) for one text, in token order. */
    public static Map<String, Integer> termFrequencies(String text) {
        Map<String, Integer> frequencies = new LinkedHashMap<>();
        for (String token : tokenize(text)) {
            frequencies.merge(token, 1, Integer::sum);
        }
        return frequencies;
    }

    /**
     * Inverse document frequency for a corpus: idf(t) = ln((N + 1) / (df + 1)) + 1.
     * Rare words (for example a specific technology) therefore weigh more
     * than words that appear in almost every project.
     */
    public static Map<String, Double> computeIdf(List<String> documents) {
        Map<String, Integer> documentFrequency = new HashMap<>();
        int count = documents == null ? 0 : documents.size();
        if (documents != null) {
            for (String document : documents) {
                for (String term : new HashSet<>(tokenize(document))) {
                    documentFrequency.merge(term, 1, Integer::sum);
                }
            }
        }
        Map<String, Double> idf = new HashMap<>();
        for (Map.Entry<String, Integer> entry : documentFrequency.entrySet()) {
            idf.put(entry.getKey(), Math.log((count + 1.0) / (entry.getValue() + 1.0)) + 1.0);
        }
        return idf;
    }

    /**
     * TF-IDF vector for one text, L2-normalised so that cosine similarity
     * is simply the dot product. Terms absent from the IDF map (for
     * example a query word that appears in no project) get an IDF of 1.
     */
    public static Map<String, Double> vectorize(String text, Map<String, Double> idf) {
        Map<String, Integer> frequencies = termFrequencies(text);
        int totalTokens = frequencies.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Double> vector = new HashMap<>();
        if (totalTokens == 0) {
            return vector;
        }
        double normSquared = 0.0;
        for (Map.Entry<String, Integer> entry : frequencies.entrySet()) {
            double termIdf = idf == null ? 1.0 : idf.getOrDefault(entry.getKey(), 1.0);
            double value = (entry.getValue() / (double) totalTokens) * termIdf;
            vector.put(entry.getKey(), value);
            normSquared += value * value;
        }
        double norm = Math.sqrt(normSquared);
        if (norm > 0) {
            vector.replaceAll((term, value) -> value / norm);
        }
        return vector;
    }

    /** TF-IDF vectors for a whole corpus, each L2-normalised. */
    public static List<Map<String, Double>> buildTfIdfVectors(List<String> documents) {
        Map<String, Double> idf = computeIdf(documents);
        List<Map<String, Double>> vectors = new ArrayList<>();
        if (documents != null) {
            for (String document : documents) {
                vectors.add(vectorize(document, idf));
            }
        }
        return vectors;
    }

    /** Cosine similarity between two (already normalised) TF-IDF vectors. */
    public static double cosineSimilarity(Map<String, Double> first, Map<String, Double> second) {
        if (first == null || second == null || first.isEmpty() || second.isEmpty()) {
            return 0.0;
        }
        Map<String, Double> smaller = first.size() <= second.size() ? first : second;
        Map<String, Double> larger = smaller == first ? second : first;
        double dot = 0.0;
        for (Map.Entry<String, Double> entry : smaller.entrySet()) {
            Double other = larger.get(entry.getKey());
            if (other != null) {
                dot += entry.getValue() * other;
            }
        }
        return Math.max(0.0, Math.min(1.0, dot));
    }

    /** Convenience: TF-IDF cosine similarity between two raw texts. */
    public static double similarity(String firstText, String secondText) {
        List<String> documents = List.of(
                firstText == null ? "" : firstText,
                secondText == null ? "" : secondText);
        List<Map<String, Double>> vectors = buildTfIdfVectors(documents);
        return cosineSimilarity(vectors.get(0), vectors.get(1));
    }

    /**
     * The shared tokens between a query and a document, in query order,
     * at most {@code topN}. Used to explain a search result in Arabic
     * ("matched on: مستشفى، جافا، اداره").
     */
    public static List<String> topSharedTerms(String query, String document, int topN) {
        Set<String> documentTerms = new HashSet<>(tokenize(document));
        List<String> shared = new ArrayList<>();
        for (String token : tokenize(query)) {
            if (documentTerms.contains(token) && !shared.contains(token)) {
                shared.add(token);
                if (shared.size() >= topN) {
                    break;
                }
            }
        }
        return shared;
    }

    /** First sentence of a text, trimmed to at most {@code maxChars}. */
    public static String firstSentence(String text, int maxChars) {
        if (isBlank(text)) {
            return "";
        }
        String trimmed = text.trim();
        int end = trimmed.length();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '.' || c == '؟' || c == '!' || c == '\n') {
                end = i + 1;
                break;
            }
        }
        String sentence = trimmed.substring(0, end).trim();
        if (sentence.length() > maxChars) {
            sentence = sentence.substring(0, Math.max(0, maxChars - 1)).trim() + "…";
        }
        return sentence;
    }
}
