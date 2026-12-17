# AndroidX Room and ML Kit supply their own consumer rules.
# Preserve the existing on-device generation library for this experimental build.
-keep class com.google.mlkit.genai.** { *; }
