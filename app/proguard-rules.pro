# Păstrăm numerele de linie în rapoartele de crash, dar ascundem numele fișierelor sursă.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# PDFBox (tom-roush): încarcă resurse și fonturi și folosește reflecție intern.
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn javax.annotation.**

# WorkManager instanțiază worker-ul prin nume.
-keep class ro.sorin.sscaner.ExpiryWorker { <init>(...); }
-keep class ro.sorin.sscaner.TransientCleanupWorker { <init>(...); }

# Enumurile din aplicație se folosesc prin nume și valori.
-keepclassmembers enum ro.sorin.sscaner.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
