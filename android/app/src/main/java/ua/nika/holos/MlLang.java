package ua.nika.holos;

/** Lite: ML Kit is not used (saves memory and size). The language of a long sentence is found by the letters and words. */
final class MlLang {
    private MlLang() { }

    static String identify(String text) {
        return "und";
    }
}
