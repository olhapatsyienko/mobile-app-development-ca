// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
// OneDrive locks files while syncing, so keep build output in a local folder that is not synced.
val localAppData = providers.environmentVariable("LOCALAPPDATA").orNull
if (localAppData != null && rootDir.path.contains("OneDrive", ignoreCase = true)) {
    val localBuildRoot = File(localAppData, "AndroidBuilds/${rootProject.name}")
    allprojects {
        val dirName = if (this == rootProject) "root" else name
        layout.buildDirectory.set(File(localBuildRoot, dirName))
    }
}