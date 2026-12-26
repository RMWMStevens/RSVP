plugins {
    id("com.android.application")
}

android {
    namespace = "dev.roelstevens.rsvp"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "dev.roelstevens.rsvp"
        minSdk = 31
        targetSdk = 37
        // The release workflow passes its run number, so each release has a higher code than the last
        val build = providers.gradleProperty("versionCode").orNull?.toInt() ?: 1
        versionCode = build
        versionName = "0.1.$build"
    }

    buildTypes {
        release {
            // R8 shrinks the APK; mapping.txt goes with each release, so crash reports stay readable
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        debug {
            // A test build installs next to the release instead of replacing it
            applicationIdSuffix = ".debug"
        }
    }

    packaging {
        resources {
            // The Kotlin compiler's own metadata: the app never reads it at runtime
            excludes += "kotlin/**"
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        // These would fail the build when a newer version comes out, with no change of ours
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
        // The widget's images are drawn for xxhdpi only, which other densities scale
        disable += "IconMissingDensityFolder"
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    constraints {
        // Minimums for lint's own tool classpath, which resolves older versions than the build classpath;
        // jose4j and jdom2 do not resolve there, and httpclient is already new enough on the build classpath
        add("androidLintTool", "org.bouncycastle:bcprov-jdk18on:1.87")
        add("androidLintTool", "org.bouncycastle:bcpkix-jdk18on:1.87")
        add("androidLintTool", "org.bouncycastle:bcutil-jdk18on:1.87")
        add("androidLintTool", "com.google.guava:guava:33.7.2-jre")
        add("androidLintTool", "org.apache.commons:commons-lang3:3.18.0")
        add("androidLintTool", "org.apache.httpcomponents:httpclient:4.5.13")
    }
    testImplementation("junit:junit:4.13.2")
}
