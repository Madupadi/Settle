buildscript {
    repositories { google() }
    dependencies { classpath("com.android.tools:r8:9.5.36") }
}

plugins {
    id("com.android.application") version "8.6.1" apply false
    id("org.jetbrains.kotlin.android") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
}
