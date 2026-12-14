// כלי שורת פקודה לאימון ולהערכה - JVM בלבד. זו לא בניית האפליקציה (היא נבנית רק ב-CI).
// מקמפל את חבילת nlu של האפליקציה עצמה, כך שהאימון מנרמל טקסט, מחשב תכונות ומחלץ משבצות בדיוק בקוד שרץ בטלפון.
// python/kotlin_cli.py בונה אותו מחדש (cliJar) כשאחד המקורות חדש מה-jar.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.3.21"
}

repositories { mavenCentral() }

dependencies {
    // org.json היא חלק מאנדרואיד; ב-JVM היא מגיעה מ-Maven Central
    implementation("org.json:json:20240303")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    sourceSets.named("main") { kotlin.srcDir("../../app/src/main/java/il/ozer/assistant/nlu") }
}

// jar אחד שאפשר להריץ, עם org.json בתוכו
tasks.register<Jar>("cliJar") {
    archiveFileName.set("nlu-cli.jar")
    destinationDirectory.set(layout.buildDirectory.dir("libs"))
    manifest { attributes["Main-Class"] = "il.ozer.assistant.nlu.cli.CliKt" }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().filter { it.name.endsWith("jar") }.map { zipTree(it) } })
}
