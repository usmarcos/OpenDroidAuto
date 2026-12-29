package it.smg.hu.config;

import org.junit.Test;

import java.util.Locale;

import static org.junit.Assert.assertEquals;

public class AppLocaleTest {
    private static String language(String choice, Locale system, String zone) {
        return AppLocale.resolve(choice, system, zone).getLanguage();
    }

    @Test
    public void automaticUsesPortugueseInSouthAmerica() {
        assertEquals("pt", language("auto", new Locale("pt", "BR"), "America/Sao_Paulo"));
        assertEquals("pt", language("auto", new Locale("es", "AR"), "America/Argentina/Buenos_Aires"));
        assertEquals("pt", language("auto", Locale.US, "America/Sao_Paulo"));
        assertEquals("pt", language("auto", Locale.US, "Brazil/East"));
    }

    @Test
    public void automaticKeepsPortugueseSystemsElsewhereAndEnglishForTheRest() {
        assertEquals("pt", language("auto", new Locale("pt", "PT"), "Europe/Lisbon"));
        assertEquals("en", language("auto", Locale.US, "America/New_York"));
        assertEquals("en", language("auto", Locale.ITALY, "Europe/Rome"));
    }

    @Test
    public void theDriverChoiceWins() {
        assertEquals("en", language("en", new Locale("pt", "BR"), "America/Sao_Paulo"));
        assertEquals("pt", language("pt", Locale.US, "America/New_York"));
    }
}
