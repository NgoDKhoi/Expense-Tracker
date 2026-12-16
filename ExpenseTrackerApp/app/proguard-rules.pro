# Keep generic signatures, annotations, and enclosing method metadata for Gson / Retrofit / Dagger 2
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Gson DTOs & JSON-serialized models across :app, :core:network, :core:ml, and :core:domain
-keep class com.example.expensetracker.core.network.**.dto.** { *; }
-keep class com.example.expensetracker.core.network.rates.ExchangeRateApi$Response { *; }
-keep class com.example.expensetracker.core.network.auth.AuthErrorMapper** { *; }
-keep class com.example.expensetracker.core.ml.VietnameseTextTokenizer$VocabConfig { *; }
-keep class com.example.expensetracker.core.ml.SpendingFeatureExtractor$ScalerConfig { *; }
-keep class com.example.expensetracker.util.ChatHistoryStore$StoredMessage { *; }
-keep class com.example.expensetracker.core.domain.model.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Retrofit service interfaces & OkHttp
-keep interface com.example.expensetracker.core.network.**.*Api { *; }
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# Room Database, Entities & DAOs
-keep class com.example.expensetracker.core.database.ExpenseDatabase { *; }
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.expensetracker.core.database.entity.** { *; }
-keep class com.example.expensetracker.core.database.dao.** { *; }
-dontwarn androidx.room.paging.**

# Dagger 2 generated Factories & MembersInjectors
-keep class * extends dagger.internal.Factory { *; }
-keep class com.example.expensetracker.**_Factory { *; }
-keep class com.example.expensetracker.**_MembersInjector { *; }
-keep class com.example.expensetracker.di.** { *; }

# TensorFlow Lite JNI & native classes
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.gpu.**
-dontwarn org.tensorflow.lite.nnapi.**

# MPAndroidChart & Glide
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}

# WorkManager Workers & Broadcast / AppWidget Receivers & Custom Views
-keep class com.example.expensetracker.core.database.sync.SyncWorker { *; }
-keep class com.example.expensetracker.sync.** { *; }
-keep class com.example.expensetracker.widget.ReceiptWidgetProvider { *; }
-keep class com.example.expensetracker.ui.widget.** { *; }

# Strip debug/verbose/info logs in Release builds so financial values never leak to Logcat
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
