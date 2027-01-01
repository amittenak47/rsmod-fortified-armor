plugins {
    id("base-conventions")
    id("integration-test-suite")
}

kotlin {
    explicitApi()

    // Lets the tests that use the real cache see what is internal, like the other tests.
    target.compilations.named("integration") {
        associateWith(target.compilations.getByName("main"))
    }
}

tasks.named<Test>("integration") {
    // See `ReferenceShapesTest` and `ReferenceEdgesTest`.
    for (name in listOf("fortified.reference", "fortified.edges")) {
        systemProperty(name, providers.systemProperty(name).getOrElse(""))
    }
    testLogging.showStandardStreams = true
}

dependencies {
    integrationImplementation(libs.jackson.databind)
    integrationImplementation(libs.openrs2.cache)
    integrationImplementation(projects.api.cache)
    integrationImplementation(projects.engine.game)
    testImplementation(libs.netty.buffer)
    testImplementation(libs.openrs2.cache)
    testImplementation(projects.api.cache)
    testImplementation(projects.engine.game)
    implementation(libs.guice)
    implementation(libs.netty.buffer)
    implementation(libs.openrs2.buffer)
    implementation(libs.openrs2.cache)
    implementation(projects.api.type.typeBuilders)
    implementation(projects.api.type.typeEditors)
    implementation(projects.api.type.typeSymbols)
    implementation(projects.api.cache)
    implementation(projects.engine.annotations)
    implementation(projects.engine.game)
    implementation(projects.engine.map)
    implementation(projects.engine.module)
}
