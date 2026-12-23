package com.ruoyi.common.utils;

import java.util.Locale;
import java.util.ResourceBundle;
import org.springframework.context.i18n.LocaleContextHolder;

/** Simple messages used by filters and by the standalone local preview. */
public final class LocalizedText {
    private LocalizedText() {}
    public static String get(String key) {
        return get(key, LocaleContextHolder.getLocale());
    }
    public static String get(String key, Locale locale) {
        Locale language = "en".equals(locale.getLanguage()) ? Locale.ENGLISH : Locale.ROOT;
        return ResourceBundle.getBundle("i18n.messages", language).getString(key);
    }
}
