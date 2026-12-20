plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.vanniktech.maven.publish")
    id("org.jetbrains.dokka")
}

val libVersion = (findProperty("libVersion") as String?)?.removePrefix("v") ?: "0.0.0-SNAPSHOT"

android {
    namespace = "io.github.adamstottdev.updater"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// API reference for the docs site: ./gradlew :updater:dokkaGeneratePublicationHtml
dokka {
    moduleName.set("android-app-auto-update")
    dokkaSourceSets.configureEach {
        sourceLink {
            localDirectory.set(file("src/main/java"))
            remoteUrl("https://github.com/adam-stott-dev/android-app-auto-update/blob/main/updater/src/main/java")
        }
    }
}

dependencies {
    // Daily background check.
    implementation("androidx.work:work-runtime:2.10.3")

    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub in local unit tests.
    testImplementation("org.json:json:20250517")
}

mavenPublishing {
    coordinates("io.github.adam-stott-dev", "android-app-auto-update", libVersion)
    // Uploads to Maven Central and releases it there once its checks pass.
    publishToMavenCentral(automaticRelease = true)
    // Maven Central needs signed files; local and JitPack builds have no key and skip it.
    if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()

    pom {
        name.set("android-app-auto-update")
        description.set("Keep a sideloaded Android or Android TV app up to date from its GitHub releases.")
        url.set("https://github.com/adam-stott-dev/android-app-auto-update")
        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/licenses/MIT")
            }
        }
        developers {
            developer {
                id.set("adam-stott-dev")
                name.set("Adam Stott")
                url.set("https://github.com/adam-stott-dev")
            }
        }
        scm {
            url.set("https://github.com/adam-stott-dev/android-app-auto-update")
            connection.set("scm:git:https://github.com/adam-stott-dev/android-app-auto-update.git")
            developerConnection.set("scm:git:ssh://git@github.com/adam-stott-dev/android-app-auto-update.git")
        }
    }
}
