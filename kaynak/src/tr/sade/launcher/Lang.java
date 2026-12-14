package tr.sade.launcher;

import java.util.Locale;

/**
 * Uygulama iki dillidir: cihaz dili Türkçeyse Türkçe, değilse İngilizce.
 * Yazılar kodun içinde yan yana durur: L("Aç", "Open").
 */
final class Lang {
    private Lang() { }

    static boolean isTr() { return "tr".equals(Locale.getDefault().getLanguage()); }

    /** Tarih, sıralama ve büyük harf için kullanılan dil */
    static Locale locale() { return isTr() ? new Locale("tr", "TR") : Locale.ENGLISH; }

    static String L(String tr, String en) { return isTr() ? tr : en; }
}
