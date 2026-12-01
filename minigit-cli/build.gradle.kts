plugins {
    application
}

dependencies {
    implementation(project(":minigit-core"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.14.5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.14.5")
}

application {
    mainClass.set("com.coolstuff.minigit.cli.Main")
}
