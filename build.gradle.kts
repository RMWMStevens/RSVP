buildscript {
    configurations.classpath {
        resolutionStrategy {
            force("org.bouncycastle:bcprov-jdk18on:1.87")
            force("org.bouncycastle:bcpkix-jdk18on:1.87")
            force("org.bouncycastle:bcutil-jdk18on:1.87")
        }
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
}
