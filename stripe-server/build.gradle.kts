plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass = "com.leacuvelo.sandbox.stripe.server.MainKt"
}

dependencies {
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
}
