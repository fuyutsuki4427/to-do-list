# Preserve annotations used by serialization and its JSON descriptors.
-keepattributes RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod

# Keep app models and the generated entry points, including private nested models.
-keep @kotlinx.serialization.Serializable class com.fuyutsuki.todolist.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class com.fuyutsuki.todolist.**
-keep class com.fuyutsuki.todolist.<1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.fuyutsuki.todolist.**$$serializer { *; }

# Supplement Room's consumer rules for app database types and the DAO projection.
-keep @androidx.room.Entity class com.fuyutsuki.todolist.data.local.** { *; }
-keep @androidx.room.Database class com.fuyutsuki.todolist.data.local.** {
    <init>(...);
}
-keepclassmembers class com.fuyutsuki.todolist.data.local.** extends androidx.room.RoomDatabase {
    <init>(...);
}
-keep class com.fuyutsuki.todolist.data.local.CompletedDateCount { *; }

# Keep line numbers and replace original source file names in release traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
