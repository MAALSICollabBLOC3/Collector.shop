package com.collector.chat.service;

import com.collector.chat.domain.PiiType;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Détecte les coordonnées de contact avant persistance.
 * La normalisation couvre les séparateurs, les variantes [at]/(at)/arobase,
 * [dot]/(dot)/point et une suite de nombres couramment écrits en lettres.
 */
@Component
public class PiiDetector {
    private static final Pattern EMAIL = Pattern.compile(
            "(?i)(?<![\\p{L}\\d._%+-])[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}(?![\\p{L}\\d])");
    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\p{L}\\d])(?:(?:\\+|00)\\s*)?\\d(?:[\\s()./-]*\\d){7,14}(?![\\p{L}\\d])");
    private static final String NUMBER_WORDS =
            "quatre-vingts?|dix-sept|dix-huit|dix-neuf|quatorze|quinze|seize|treize|douze|onze|soixante|cinquante|quarante|trente|vingt|dix|zero|un|une|deux|trois|quatre|cinq|six|sept|huit|neuf";
    private static final Pattern SPOKEN_NUMBER_TOKEN = Pattern.compile("(?i)dix-sept|dix-huit|dix-neuf|quatre-vingts?|[a-z]+");
    private static final Pattern SPOKEN_NUMBER_SEQUENCE = Pattern.compile(
            "(?i)(?<![\\p{L}])(?:(?>" + NUMBER_WORDS + ")(?![\\p{L}])(?:[\\s,./-]++|$)){7,}+");
    private static final Map<String, String> SPOKEN_DIGITS = spokenDigits();

    public Set<PiiType> detect(String content) {
        if (content == null || content.isBlank()) {
            return Set.of();
        }
        String normalized = normalize(content);
        EnumSet<PiiType> found = EnumSet.noneOf(PiiType.class);
        if (EMAIL.matcher(normalized).find()) {
            found.add(PiiType.EMAIL);
        }
        Matcher phoneMatcher = PHONE.matcher(normalized);
        while (phoneMatcher.find()) {
            long digits = phoneMatcher.group().chars().filter(Character::isDigit).count();
            if (digits >= 8 && digits <= 15) {
                found.add(PiiType.PHONE);
                break;
            }
        }
        return Set.copyOf(found);
    }

    private static String normalize(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);

        normalized = normalized.replaceAll(
                "(?i)\\s*(?:\\[at\\]|\\(at\\)|\\{at\\}|arobase|arobaze)\\s*", "@");
        normalized = normalized.replaceAll(
                "(?i)\\s*(?:\\[dot\\]|\\(dot\\)|\\{dot\\})\\s*", ".");
        normalized = normalized.replaceAll("(?i)\\s+at\\s+", "@");
        normalized = normalized.replaceAll("(?i)\\s+dot\\s+", ".");
        normalized = normalized.replaceAll("(?i)\\s+point\\s+", ".");
        normalized = normalized.replaceAll("\\s*@\\s*", "@")
                .replaceAll("\\s*\\.\\s*", ".");

        Matcher spoken = SPOKEN_NUMBER_SEQUENCE.matcher(normalized);
        StringBuffer digits = new StringBuffer();
        while (spoken.find()) {
            StringBuilder replacement = new StringBuilder();
            Matcher tokens = SPOKEN_NUMBER_TOKEN.matcher(spoken.group());
            while (tokens.find()) {
                replacement.append(SPOKEN_DIGITS.getOrDefault(tokens.group().toLowerCase(Locale.ROOT), ""));
            }
            spoken.appendReplacement(digits, Matcher.quoteReplacement(replacement.toString()));
        }
        spoken.appendTail(digits);
        return digits.toString();
    }

    private static Map<String, String> spokenDigits() {
        Map<String, String> values = new HashMap<>();
        values.put("zero", "0");
        values.put("un", "1");
        values.put("une", "1");
        values.put("deux", "2");
        values.put("trois", "3");
        values.put("quatre", "4");
        values.put("cinq", "5");
        values.put("six", "6");
        values.put("sept", "7");
        values.put("huit", "8");
        values.put("neuf", "9");
        values.put("dix", "10");
        values.put("onze", "11");
        values.put("douze", "12");
        values.put("treize", "13");
        values.put("quatorze", "14");
        values.put("quinze", "15");
        values.put("seize", "16");
        values.put("dix-sept", "17");
        values.put("dix-huit", "18");
        values.put("dix-neuf", "19");
        values.put("vingt", "20");
        values.put("trente", "30");
        values.put("quarante", "40");
        values.put("cinquante", "50");
        values.put("soixante", "60");
        values.put("quatre-vingt", "80");
        values.put("quatre-vingts", "80");
        return Map.copyOf(values);
    }
}
