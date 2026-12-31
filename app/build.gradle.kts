plugins {
    alias(libs.plugins.android.application)
}

val licenseNoticeDir = layout.buildDirectory.dir("generated/licenseNotice")

val licenseNotice = tasks.register<Copy>("licenseNotice") {
    from(rootProject.layout.projectDirectory) {
        include("AGENTS.md", "CLAUDE.md", "GEMINI.md")
    }
    into(licenseNoticeDir)
}

tasks.named("preBuild") {
    dependsOn(licenseNotice)
}

android {
    namespace = "com.kooo.evcam"
    compileSdk = 36

    signingConfigs {
        create("release") {
            val customStore = System.getenv("ZEEKR_KEYSTORE")
            if (!customStore.isNullOrBlank() && file(customStore).exists()) {
                storeFile = file(customStore)
                storePassword = System.getenv("ZEEKR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ZEEKR_KEY_ALIAS")
                keyPassword = System.getenv("ZEEKR_KEY_PASSWORD")
            } else {
                storeFile = file("../keystore/release.jks")
                storePassword = "android"
                keyAlias = "apkeasytool"
                keyPassword = "android"
            }
        }
    }

    defaultConfig {
        applicationId = "io.github.dts88.zeekrshortcut"
        minSdk = 28
        targetSdk = 36
        versionCode = 401
        versionName = "4.28.0-alpha"
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }

    sourceSets {
        getByName("main") {
            assets.directories.add(licenseNoticeDir.get().asFile.path)
        }
    }

}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation(libs.recyclerview)
    implementation(libs.cardview)

    implementation("com.google.code.gson:gson:2.10.1")

    implementation("com.github.bumptech.glide:glide:4.16.0")
    annotationProcessor("com.github.bumptech.glide:compiler:4.16.0")

    implementation("androidx.work:work-runtime:2.9.0")

    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("com.google.zxing:core:3.5.1")

    implementation(libs.media3.exoplayer)

    implementation("androidx.preference:preference:1.2.1")
    implementation("androidx.slidingpanelayout:slidingpanelayout:1.2.0")

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
