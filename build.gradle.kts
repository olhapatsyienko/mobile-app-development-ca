// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// OneDrive locks files in build/ while it syncs them, which makes Gradle fail with
// "Unable to delete directory ...". When the project is inside OneDrive, put build output
// in %LOCALAPPDATA%\AndroidBuilds instead, where OneDrive does not sync.
val localAppData: String? = System.getenv("LOCALAPPDATA")
if (localAppData != null && rootDir.path.contains("OneDrive", ignoreCase = true)) {
    val localBuildRoot = File(localAppData, "AndroidBuilds/${rootProject.name}")
    allprojects {
        val subDir = if (this == rootProject) "root" else path.removePrefix(":").replace(':', '/')
        layout.buildDirectory.set(File(localBuildRoot, subDir))
    }
}