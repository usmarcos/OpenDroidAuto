package it.smg.hu.config;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Applies the interface language chosen in the app, independently of the head unit language. */
public final class AppLocale {
    public static final String AUTO = "auto";
    public static final String PORTUGUESE = "pt";
    public static final String ENGLISH = "en";

    private static final List<String> SOUTH_AMERICA = Arrays.asList(
            "AR", "BO", "BR", "CL", "CO", "EC", "FK", "GF", "GY", "PE", "PY", "SR", "UY", "VE");

    // Head units are often left in English with only the clock set to the right region.
    private static final List<String> SOUTH_AMERICA_ZONES = Arrays.asList(
            "Araguaina", "Asuncion", "Bahia", "Belem", "Boa_Vista", "Bogota", "Buenos_Aires",
            "Campo_Grande", "Caracas", "Cayenne", "Cuiaba", "Eirunepe", "Fortaleza", "Guayaquil",
            "Guyana", "La_Paz", "Lima", "Maceio", "Manaus", "Montevideo", "Noronha", "Paramaribo",
            "Porto_Acre", "Porto_Velho", "Punta_Arenas", "Recife", "Rio_Branco", "Santarem",
            "Santiago", "Sao_Paulo");

    private AppLocale() {}

    static Locale resolve(String choice, Locale system, String timeZone) {
        boolean portuguese;
        if (PORTUGUESE.equals(choice) || ENGLISH.equals(choice)) {
            portuguese = PORTUGUESE.equals(choice);
        } else {
            portuguese = "pt".equals(system.getLanguage())
                    || SOUTH_AMERICA.contains(system.getCountry())
                    || isSouthAmericanZone(timeZone);
        }
        return portuguese ? new Locale("pt", "BR") : Locale.ENGLISH;
    }

    private static boolean isSouthAmericanZone(String timeZone) {
        return timeZone != null && (timeZone.startsWith("America/Argentina/") || timeZone.startsWith("Brazil/")
                || (timeZone.startsWith("America/")
                && SOUTH_AMERICA_ZONES.contains(timeZone.substring("America/".length()))));
    }

    /** API 15 has no createConfigurationContext(), so the shared resources are updated in place. */
    @SuppressWarnings("deprecation")
    public static void apply(Context context) {
        Locale locale = resolve(Settings.instance().appearance.language(),
                Resources.getSystem().getConfiguration().locale, TimeZone.getDefault().getID());
        Resources resources = context.getResources();
        Configuration configuration = new Configuration(resources.getConfiguration());
        configuration.locale = locale;
        resources.updateConfiguration(configuration, resources.getDisplayMetrics());
    }
}
