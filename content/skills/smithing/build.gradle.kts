plugins {
    id("base-conventions")
    id("integration-test-suite")
}

dependencies {
    implementation(projects.api.pluginCommons)
    implementation(projects.api.scriptAdvanced)
    implementation(projects.api.spells)
    integrationImplementation(libs.clikt)
    integrationImplementation(libs.rsprot.api)
    integrationImplementation(projects.api.gameProcess)
    integrationImplementation(projects.api.net)
    integrationImplementation(projects.api.npc)
    integrationImplementation(projects.api.pluginCommons)
    integrationImplementation(projects.api.realm)
    integrationImplementation(projects.api.registry)
    integrationImplementation(projects.engine.annotations)
    integrationImplementation(projects.server.app)
    testImplementation(libs.fastutil)
    testImplementation(libs.flyway.core)
    testImplementation(libs.guice)
    testImplementation(libs.kotlin.coroutines.core)
    testImplementation(libs.netty.buffer)
    testImplementation(libs.openrs2.cache)
    testImplementation(libs.rsprot.api)
    testImplementation(projects.api.account)
    testImplementation(projects.api.areaChecker)
    testImplementation(projects.api.cache)
    testImplementation(projects.api.db)
    testImplementation(projects.api.gameProcess)
    testImplementation(projects.api.invPlugin)
    testImplementation(projects.api.market)
    testImplementation(projects.api.net)
    testImplementation(projects.api.spellsRunes)
    testImplementation(projects.api.testing.testFactory)
    testImplementation(projects.api.type.typeSymbols)
    testImplementation(projects.api.type.typeUpdater)
}

tasks.test {
    systemProperty("junit.jupiter.execution.parallel.enabled", false)
    testLogging {
        showStandardStreams = true
        events("passed", "failed")
    }
}
