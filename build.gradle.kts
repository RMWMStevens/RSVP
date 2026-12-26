buildscript {
    dependencies {
        constraints {
            // AGP asks for versions with known security holes. Remove a line once AGP asks for this version or newer.
            classpath("org.bouncycastle:bcprov-jdk18on:1.87")
            classpath("org.bouncycastle:bcpkix-jdk18on:1.87")
            classpath("org.bouncycastle:bcutil-jdk18on:1.87")
        }
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
}
