package com.fivedlink.app;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

final class AppLanguage {
    static final String[] CODES = {"en", "ru", "ar"};
    static final String[] NAMES = {"English", "Русский", "العربية"};
    static String selected(Context context) {
        String code = context.getSharedPreferences("app_language", Context.MODE_PRIVATE).getString("code", "en");
        return code.equals("ru") || code.equals("ar") ? code : "en";
    }
    static void save(Context context, String code) {
        context.getSharedPreferences("app_language", Context.MODE_PRIVATE).edit().putString("code", code).apply();
    }
    static Context wrap(Context context) {
        Locale locale = new Locale(selected(context));
        Locale.setDefault(locale);
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(locale);
        configuration.setLayoutDirection(locale);
        return context.createConfigurationContext(configuration);
    }
    private AppLanguage() { }
}
