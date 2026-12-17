import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.heavyplume.fmflasher"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.heavyplume.fmflasher"
        minSdk = 30
        targetSdk = 37
        versionCode = 13
        versionName = "1.8"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

abstract class PackagePrivacyPolicy : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val policy: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun packagePolicy() {
        val directory = outputDirectory.get().asFile
        directory.mkdirs()
        policy.get().asFile.copyTo(directory.resolve("PRIVACY_POLICY.md"), overwrite = true)
    }
}

androidComponents {
    onVariants { variant ->
        val packagePolicy = tasks.register<PackagePrivacyPolicy>("package${variant.name.replaceFirstChar { it.uppercase() }}PrivacyPolicy") {
            policy.set(rootProject.layout.projectDirectory.file("PRIVACY_POLICY.md"))
            outputDirectory.set(layout.buildDirectory.dir("generated/privacyPolicy/${variant.name}"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(packagePolicy, PackagePrivacyPolicy::outputDirectory)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
